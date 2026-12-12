terraform {
  required_version = ">= 1.11"

  required_providers {
    archive = {
      source  = "hashicorp/archive"
      version = "~> 2.7"
    }
    aws = {
      source  = "hashicorp/aws"
      version = "~> 6.0"
    }
  }
}

variable "name" {
  description = "Environment resource prefix."
  type        = string
}

variable "environment" {
  description = "Environment name."
  type        = string
}

variable "region" {
  description = "AWS region."
  type        = string
}

variable "subnet_ids" {
  description = "Private application subnets for Lambda ENIs."
  type        = list(string)
}

variable "security_group_id" {
  description = "Relay Lambda security group."
  type        = string
}

variable "functions_dir" {
  description = "Functions package directory (contains built dist bundles)."
  type        = string
}

variable "table_name" {
  description = "D-01 DynamoDB table name."
  type        = string
}

variable "table_arn" {
  description = "D-01 DynamoDB table ARN."
  type        = string
}

variable "stream_arn" {
  description = "D-01 NEW_IMAGE stream ARN."
  type        = string
}

variable "bucket_name" {
  description = "KYC document bucket name."
  type        = string
}

variable "broker_private_ip" {
  description = "Broker private IP address."
  type        = string
}

variable "rabbitmq_credentials_secret_arn" {
  description = "Existing RabbitMQ admin password secret ARN."
  type        = string
}

variable "kafka_password_secret_arn" {
  description = "SCRAM password secret ARN for smart-kyc-onboarding-service."
  type        = string
}

variable "broker_ca_parameter_name" {
  description = "SSM parameter containing the private broker CA certificate."
  type        = string
}

locals {
  lambda_prefix = "${var.name}-smart-kyc-onboarding"
}

data "aws_caller_identity" "current" {}

data "archive_file" "s3_upload" {
  type        = "zip"
  source_file = "${var.functions_dir}/dist/s3-upload-relay.js"
  output_path = "${path.root}/.terraform/${local.lambda_prefix}-s3-upload.zip"
}

data "archive_file" "ddb_outbox" {
  type        = "zip"
  source_file = "${var.functions_dir}/dist/ddb-outbox-relay.js"
  output_path = "${path.root}/.terraform/${local.lambda_prefix}-ddb-outbox.zip"
}

resource "aws_sqs_queue" "s3_upload_failures" {
  name                      = "${local.lambda_prefix}-s3-failures"
  message_retention_seconds = 1209600
  sqs_managed_sse_enabled   = true
}

resource "aws_sqs_queue" "ddb_outbox_failures" {
  name                      = "${local.lambda_prefix}-outbox-failures"
  message_retention_seconds = 1209600
  sqs_managed_sse_enabled   = true
}

resource "aws_cloudwatch_log_group" "s3_upload" {
  name              = "/aws/lambda/${local.lambda_prefix}-s3-upload"
  retention_in_days = 14
}

resource "aws_cloudwatch_log_group" "ddb_outbox" {
  name              = "/aws/lambda/${local.lambda_prefix}-ddb-outbox"
  retention_in_days = 14
}

resource "aws_iam_role" "s3_upload" {
  name = "${local.lambda_prefix}-s3-upload"

  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Service = "lambda.amazonaws.com" }
      Action    = "sts:AssumeRole"
    }]
  })
}

resource "aws_iam_role" "ddb_outbox" {
  name = "${local.lambda_prefix}-ddb-outbox"

  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Service = "lambda.amazonaws.com" }
      Action    = "sts:AssumeRole"
    }]
  })
}

data "aws_iam_policy_document" "s3_upload" {
  statement {
    sid       = "WriteFunctionLogs"
    actions   = ["logs:CreateLogStream", "logs:PutLogEvents"]
    resources = ["${aws_cloudwatch_log_group.s3_upload.arn}:*"]
  }

  statement {
    sid       = "ReadDocumentType"
    actions   = ["dynamodb:GetItem"]
    resources = [var.table_arn]
  }

  statement {
    sid       = "ReadRabbitMqCredentials"
    actions   = ["secretsmanager:GetSecretValue"]
    resources = [var.rabbitmq_credentials_secret_arn]
  }

  statement {
    sid       = "ReadBrokerCa"
    actions   = ["ssm:GetParameter"]
    resources = ["arn:aws:ssm:${var.region}:${data.aws_caller_identity.current.account_id}:parameter${var.broker_ca_parameter_name}"]
  }

  statement {
    sid = "WriteS3FailureDestination"
    actions = [
      "sqs:SendMessage",
    ]
    resources = [aws_sqs_queue.s3_upload_failures.arn]
  }

  statement {
    sid = "ManageLambdaNetworkInterfaces"
    actions = [
      "ec2:CreateNetworkInterface",
      "ec2:DescribeNetworkInterfaces",
      "ec2:DeleteNetworkInterface",
      "ec2:AssignPrivateIpAddresses",
      "ec2:UnassignPrivateIpAddresses",
    ]
    resources = ["*"]
  }
}

data "aws_iam_policy_document" "ddb_outbox" {
  statement {
    sid       = "WriteFunctionLogs"
    actions   = ["logs:CreateLogStream", "logs:PutLogEvents"]
    resources = ["${aws_cloudwatch_log_group.ddb_outbox.arn}:*"]
  }

  statement {
    sid       = "ReadStream"
    actions   = ["dynamodb:DescribeStream", "dynamodb:GetRecords", "dynamodb:GetShardIterator", "dynamodb:ListStreams"]
    resources = [var.stream_arn, var.table_arn]
  }

  statement {
    sid       = "ReadKafkaCredentials"
    actions   = ["secretsmanager:GetSecretValue"]
    resources = [var.kafka_password_secret_arn]
  }

  statement {
    sid       = "ReadBrokerCa"
    actions   = ["ssm:GetParameter"]
    resources = ["arn:aws:ssm:${var.region}:${data.aws_caller_identity.current.account_id}:parameter${var.broker_ca_parameter_name}"]
  }

  statement {
    sid       = "WriteStreamFailureDestination"
    actions   = ["sqs:SendMessage"]
    resources = [aws_sqs_queue.ddb_outbox_failures.arn]
  }

  statement {
    sid = "ManageLambdaNetworkInterfaces"
    actions = [
      "ec2:CreateNetworkInterface",
      "ec2:DescribeNetworkInterfaces",
      "ec2:DeleteNetworkInterface",
      "ec2:AssignPrivateIpAddresses",
      "ec2:UnassignPrivateIpAddresses",
    ]
    resources = ["*"]
  }
}

resource "aws_iam_role_policy" "s3_upload" {
  name   = "${local.lambda_prefix}-s3-upload"
  role   = aws_iam_role.s3_upload.id
  policy = data.aws_iam_policy_document.s3_upload.json
}

resource "aws_iam_role_policy" "ddb_outbox" {
  name   = "${local.lambda_prefix}-ddb-outbox"
  role   = aws_iam_role.ddb_outbox.id
  policy = data.aws_iam_policy_document.ddb_outbox.json
}

resource "aws_lambda_function" "s3_upload" {
  function_name    = "${local.lambda_prefix}-s3-upload"
  role             = aws_iam_role.s3_upload.arn
  runtime          = "nodejs24.x"
  architectures    = ["arm64"]
  handler          = "s3-upload-relay.handler"
  filename         = data.archive_file.s3_upload.output_path
  source_code_hash = data.archive_file.s3_upload.output_base64sha256
  timeout          = 30
  memory_size      = 256

  environment {
    variables = {
      KYC_DOCUMENTS_BUCKET            = var.bucket_name
      DYNAMODB_TABLE_NAME             = var.table_name
      RABBITMQ_URL                    = "amqps://${var.broker_private_ip}:5671/solidaria"
      RABBITMQ_USERNAME               = "admin"
      RABBITMQ_CREDENTIALS_SECRET_ARN = var.rabbitmq_credentials_secret_arn
      BROKER_CA_PARAMETER_NAME        = var.broker_ca_parameter_name
    }
  }

  vpc_config {
    subnet_ids         = var.subnet_ids
    security_group_ids = [var.security_group_id]
  }

  depends_on = [
    aws_iam_role_policy.s3_upload,
    aws_cloudwatch_log_group.s3_upload,
  ]
}

resource "aws_lambda_function" "ddb_outbox" {
  function_name    = "${local.lambda_prefix}-ddb-outbox"
  role             = aws_iam_role.ddb_outbox.arn
  runtime          = "nodejs24.x"
  architectures    = ["arm64"]
  handler          = "ddb-outbox-relay.lambdaHandler"
  filename         = data.archive_file.ddb_outbox.output_path
  source_code_hash = data.archive_file.ddb_outbox.output_base64sha256
  timeout          = 30
  memory_size      = 512

  environment {
    variables = {
      KAFKA_USERNAME            = "smart-kyc-onboarding-service"
      KAFKA_PASSWORD_SECRET_ARN = var.kafka_password_secret_arn
      KAFKA_BROKER_ENDPOINT     = "${var.broker_private_ip}:9092"
      BROKER_CA_PARAMETER_NAME  = var.broker_ca_parameter_name
    }
  }

  vpc_config {
    subnet_ids         = var.subnet_ids
    security_group_ids = [var.security_group_id]
  }

  depends_on = [
    aws_iam_role_policy.ddb_outbox,
    aws_cloudwatch_log_group.ddb_outbox,
  ]
}

resource "aws_lambda_function_event_invoke_config" "s3_upload" {
  function_name                = aws_lambda_function.s3_upload.function_name
  maximum_event_age_in_seconds = 3600
  maximum_retry_attempts       = 2

  destination_config {
    on_failure {
      destination = aws_sqs_queue.s3_upload_failures.arn
    }
  }
}

resource "aws_lambda_event_source_mapping" "ddb_outbox" {
  event_source_arn                   = var.stream_arn
  function_name                      = aws_lambda_function.ddb_outbox.arn
  starting_position                  = "LATEST"
  batch_size                         = 100
  maximum_batching_window_in_seconds = 1
  maximum_record_age_in_seconds      = 604800
  maximum_retry_attempts             = 5
  bisect_batch_on_function_error     = true
  function_response_types            = ["ReportBatchItemFailures"]

  filter_criteria {
    filter {
      pattern = jsonencode({
        eventName = ["INSERT"]
        dynamodb = {
          NewImage = {
            entity = { S = ["Outbox"] }
          }
        }
      })
    }
  }

  destination_config {
    on_failure {
      destination_arn = aws_sqs_queue.ddb_outbox_failures.arn
    }
  }
}

output "s3_upload_function_arn" {
  description = "S3 ObjectCreated relay Lambda ARN."
  value       = aws_lambda_function.s3_upload.arn
}

output "s3_upload_function_name" {
  description = "S3 ObjectCreated relay Lambda name."
  value       = aws_lambda_function.s3_upload.function_name
}

output "ddb_outbox_function_arn" {
  description = "DynamoDB Streams outbox relay Lambda ARN."
  value       = aws_lambda_function.ddb_outbox.arn
}
