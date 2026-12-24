# Amazon API Gateway HTTP API of one account (KAN-32; KAN-2 section 6.4, ADR-095, ADR-115).
# It is the single public entry of the environment and needs no domain of our own: clients use the
# invoke URL https://<id>.execute-api.<region>.amazonaws.com for the web client (/), MS-17 (/auth/*)
# and the GraphQL APIs (/api/*). Everything goes through a VPC link to the ALB that the AWS Load
# Balancer Controller creates from the Ingresses of the shared Helm chart; the web client is a pod
# like any service, so the browser sees one origin (cookie, PKCE and issuer need nothing else).
#
# The integration adds X-Origin-Verify (the ALB only forwards requests that carry it). The public
# host reaches the pods in the Host/X-Forwarded-* headers, from which MS-17 derives its issuer.
#
# The ALB is recreated in every session, so the integration exists only when the caller passes the
# listener ARN of the current ALB: session-start applies twice (ADR-088): the first pass creates
# the cluster and the Ingress, the second finds the ALB and wires the routes.
# The API itself, its stage and the VPC link have no hourly price and stay between sessions.
# The JWT authorizer of the MS-17 issuer is attached when MS-17 issues tokens (KAN-18).

terraform {
  required_version = ">= 1.11"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 6.0"
    }
    random = {
      source  = "hashicorp/random"
      version = "~> 3.6"
    }
  }
}

variable "name" {
  description = "Name prefix, for example solidaria-qa-a1."
  type        = string
}

variable "environment" {
  description = "Environment: qa or prod. Names the origin-verify secret, which the deployment scripts read."
  type        = string
}

variable "vpc_id" {
  description = "VPC of the account."
  type        = string
}

variable "subnet_ids" {
  description = "Private application subnets for the VPC link."
  type        = list(string)
}

variable "alb_security_group_id" {
  description = "Security group of the VPC link, admitted by the ALB (it is the backend security group of the Ingress)."
  type        = string
}

variable "alb_listener_arn" {
  description = "HTTP listener of the current ALB; empty outside sessions or in the first pass of session-start."
  type        = string
  default     = ""
}

variable "route_keys" {
  description = "Routes sent to the ALB. The default route carries the web client and the services alike; the Ingress rules of the ALB choose the pod."
  type        = list(string)
  default     = ["$default"]
}

variable "remote_apis" {
  description = "Path prefix to the invoke URL of the HTTP API of another account that serves it."
  type        = map(string)
  default     = {}
}

variable "cors_allow_origins" {
  description = "Strict CORS allow-list. The web client is served from the same invoke URL and needs no entry."
  type        = list(string)
  default     = []
}

variable "throttling_rate_limit" {
  description = "Steady-state requests per second of the stage."
  type        = number
  default     = 200
}

variable "throttling_burst_limit" {
  description = "Burst of the stage."
  type        = number
  default     = 400
}

resource "random_password" "origin_verify" {
  length  = 40
  special = false
}

# The name keeps the path of the former edge module: helm-deploy.sh and smoke.sh read it.
resource "aws_secretsmanager_secret" "origin_verify" {
  name                    = "/solidaria/${var.environment}/edge/origin-verify"
  description             = "Value of the X-Origin-Verify header that the HTTP API sends and the ALB requires."
  recovery_window_in_days = 0
}

resource "aws_secretsmanager_secret_version" "origin_verify" {
  secret_id     = aws_secretsmanager_secret.origin_verify.id
  secret_string = random_password.origin_verify.result
}

resource "aws_security_group" "vpc_link" {
  name        = "${var.name}-vpc-link"
  description = "VPC link of the HTTP API towards the ALB"
  vpc_id      = var.vpc_id

  tags = {
    Name = "${var.name}-vpc-link"
  }
}

resource "aws_vpc_security_group_egress_rule" "vpc_link_alb" {
  security_group_id            = aws_security_group.vpc_link.id
  description                  = "HTTP to the ALB"
  ip_protocol                  = "tcp"
  from_port                    = 80
  to_port                      = 80
  referenced_security_group_id = var.alb_security_group_id
}

resource "aws_vpc_security_group_ingress_rule" "alb_from_vpc_link" {
  security_group_id            = var.alb_security_group_id
  description                  = "HTTP from the VPC link of the HTTP API"
  ip_protocol                  = "tcp"
  from_port                    = 80
  to_port                      = 80
  referenced_security_group_id = aws_security_group.vpc_link.id
}

resource "aws_apigatewayv2_vpc_link" "this" {
  name               = var.name
  subnet_ids         = var.subnet_ids
  security_group_ids = [aws_security_group.vpc_link.id]
}

resource "aws_apigatewayv2_api" "this" {
  name          = var.name
  protocol_type = "HTTP"
  description   = "Client entry of ${var.name} (HTTP API > VPC link > ALB > pods)"

  dynamic "cors_configuration" {
    for_each = length(var.cors_allow_origins) > 0 ? [1] : []

    content {
      allow_origins     = var.cors_allow_origins
      allow_methods     = ["GET", "POST", "OPTIONS"]
      allow_headers     = ["authorization", "content-type", "x-correlation-id"]
      allow_credentials = true
      max_age           = 600
    }
  }
}

resource "aws_cloudwatch_log_group" "access" {
  name              = "/solidaria/${var.name}/http-api"
  retention_in_days = 30
}

resource "aws_apigatewayv2_stage" "default" {
  api_id      = aws_apigatewayv2_api.this.id
  name        = "$default"
  auto_deploy = true

  default_route_settings {
    throttling_rate_limit  = var.throttling_rate_limit
    throttling_burst_limit = var.throttling_burst_limit
  }

  access_log_settings {
    destination_arn = aws_cloudwatch_log_group.access.arn
    format = jsonencode({
      requestId = "$context.requestId"
      ip        = "$context.identity.sourceIp"
      method    = "$context.httpMethod"
      path      = "$context.path"
      status    = "$context.status"
      latency   = "$context.integrationLatency"
      error     = "$context.integrationErrorMessage"
    })
  }
}

resource "aws_apigatewayv2_integration" "alb" {
  count = var.alb_listener_arn == "" ? 0 : 1

  api_id                 = aws_apigatewayv2_api.this.id
  integration_type       = "HTTP_PROXY"
  integration_method     = "ANY"
  integration_uri        = var.alb_listener_arn
  connection_type        = "VPC_LINK"
  connection_id          = aws_apigatewayv2_vpc_link.this.id
  payload_format_version = "1.0"
  timeout_milliseconds   = 29000

  request_parameters = sensitive({
    "overwrite:header.X-Origin-Verify" = random_password.origin_verify.result
    # X-Forwarded-For/Proto/Port/Host are restricted, and the ALB (HTTP listener) overwrites
    # X-Forwarded-Proto with "http". The pods read the real scheme from this header instead.
    "overwrite:header.X-Public-Proto" = "https"
    "overwrite:header.X-Public-Port"  = "443"
  })
}

resource "aws_apigatewayv2_route" "alb" {
  for_each = var.alb_listener_arn == "" ? toset([]) : toset(var.route_keys)

  api_id    = aws_apigatewayv2_api.this.id
  route_key = each.value
  target    = "integrations/${aws_apigatewayv2_integration.alb[0].id}"
}

output "api_endpoint" {
  description = "Invoke URL of the HTTP API (public origin of the environment)."
  value       = aws_apigatewayv2_api.this.api_endpoint
}

output "api_id" {
  description = "HTTP API identifier."
  value       = aws_apigatewayv2_api.this.id
}

output "routes_wired" {
  description = "True when the routes point to an ALB."
  value       = var.alb_listener_arn != ""
}

# APIs of other accounts, behind the same public entry. The path travels unchanged.
resource "aws_apigatewayv2_integration" "remote" {
  for_each = var.remote_apis

  api_id             = aws_apigatewayv2_api.this.id
  integration_type   = "HTTP_PROXY"
  integration_method = "ANY"
  integration_uri    = each.value

  request_parameters = {
    "overwrite:path" = "$request.path"
  }
  timeout_milliseconds = 29000
}

resource "aws_apigatewayv2_route" "remote" {
  for_each = var.remote_apis

  api_id    = aws_apigatewayv2_api.this.id
  route_key = "ANY ${each.key}/{proxy+}"
  target    = "integrations/${aws_apigatewayv2_integration.remote[each.key].id}"
}
