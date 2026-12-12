# Account slot A1 of one environment (KAN-29 to KAN-33).
#
# Applied by the self-hosted runner of the account:
#   infra.yml    on a push to qa (QA) or main (Production), with the current session value
#   session.yml  session=on (twice: the second pass wires the HTTP API to the ALB) or session=off
#
# Resources with an hourly price depend on var.session: NAT gateways, SSM endpoints, EKS cluster
# and node group, Valkey, the Elastic IP of the broker. Aurora, the broker instance and the domain
# controller are stopped, not deleted. The rest (VPC, ECR, S3, CloudFront, HTTP API, secrets,
# parameters, SNS, log groups) has no hourly price and stays.

locals {
  environment_tag = var.environment == "prod" ? "production" : "qa"
  name            = "solidaria-${var.environment}-${lower(var.slot)}"
  session_on      = var.session == "on"
  ms02            = var.platform_slot && contains(var.services, "smart-kyc-onboarding-service")
  kyc_bucket_name = "kyc-documents-${var.environment}"
  messaging_dir   = "${path.root}/../../../../messaging"
  ad_dir          = "${path.root}/../../../../ad"
}

# ---------------------------------------------------------------------------------------------
# Permanent network and runner, created by infra/terraform/bootstrap
# ---------------------------------------------------------------------------------------------
data "aws_vpc" "this" {
  tags = {
    Name = local.name
  }
}

data "aws_subnets" "public" {
  filter {
    name   = "vpc-id"
    values = [data.aws_vpc.this.id]
  }

  tags = {
    tier = "public"
  }
}

data "aws_subnet" "public" {
  for_each = toset(data.aws_subnets.public.ids)

  id = each.value
}

data "aws_security_group" "runner" {
  vpc_id = data.aws_vpc.this.id
  name   = "${local.name}-runner"
}

locals {
  public_subnets     = sort([for subnet in data.aws_subnet.public : "${subnet.availability_zone}|${subnet.id}"])
  availability_zones = [for entry in local.public_subnets : split("|", entry)[0]]
  public_subnet_ids  = [for entry in local.public_subnets : split("|", entry)[1]]
}

# ---------------------------------------------------------------------------------------------
# Persistent security groups (no hourly price): the stores and the broker admit them, so their
# rules survive the recreation of the cluster at every session.
# ---------------------------------------------------------------------------------------------
resource "aws_security_group" "nodes" {
  name        = "${local.name}-nodes"
  description = "Added to every EKS node of ${local.name}"
  vpc_id      = data.aws_vpc.this.id

  tags = {
    Name = "${local.name}-nodes"
  }
}

resource "aws_vpc_security_group_ingress_rule" "nodes_self" {
  security_group_id            = aws_security_group.nodes.id
  description                  = "Node to node"
  ip_protocol                  = "-1"
  referenced_security_group_id = aws_security_group.nodes.id
}

# Pods reach AWS APIs, the broker Elastic IP and image registries through the NAT gateway.
#trivy:ignore:AVD-AWS-0104
resource "aws_vpc_security_group_egress_rule" "nodes_all" {
  security_group_id = aws_security_group.nodes.id
  description       = "Outbound"
  ip_protocol       = "-1"
  cidr_ipv4         = "0.0.0.0/0"
}

resource "aws_security_group" "alb" {
  name        = "${local.name}-alb"
  description = "ALB of the Ingress (AWS Load Balancer Controller); admits the VPC link"
  vpc_id      = data.aws_vpc.this.id

  tags = {
    Name = "${local.name}-alb"
  }
}

resource "aws_vpc_security_group_egress_rule" "alb_nodes" {
  security_group_id            = aws_security_group.alb.id
  description                  = "To the pods on the nodes"
  ip_protocol                  = "tcp"
  from_port                    = 0
  to_port                      = 65535
  referenced_security_group_id = aws_security_group.nodes.id
}

# The ALB reaches the pods by IP (target-type ip), and the pods sit on the ENIs of the nodes. The
# egress rule above is not enough: the nodes must admit the ALB. The AWS Load Balancer Controller
# is meant to add this rule itself, but it does not in the Learner Lab (targets stay unhealthy with
# Target.Timeout), so it is declared here, on a security group that survives the sessions.
resource "aws_vpc_security_group_ingress_rule" "nodes_from_alb" {
  security_group_id            = aws_security_group.nodes.id
  description                  = "Pod ports from the ALB of the Ingress"
  ip_protocol                  = "tcp"
  from_port                    = 1024
  to_port                      = 65535
  referenced_security_group_id = aws_security_group.alb.id
}

resource "aws_security_group" "kyc_relays" {
  count = local.ms02 ? 1 : 0

  name        = "${local.name}-smart-kyc-relays"
  description = "MS-02 S3 and DynamoDB relay Lambdas"
  vpc_id      = data.aws_vpc.this.id

  tags = {
    Name = "${local.name}-smart-kyc-relays"
  }
}

resource "aws_vpc_security_group_egress_rule" "kyc_relays" {
  count = local.ms02 ? 1 : 0

  security_group_id = aws_security_group.kyc_relays[0].id
  description       = "Relay access to AWS APIs through the private-subnet NAT route"
  ip_protocol       = "-1"
  cidr_ipv4         = "0.0.0.0/0"
}

locals {
  store_clients = {
    nodes   = aws_security_group.nodes.id
    bastion = module.bastion.security_group_id
  }
  broker_clients = merge(local.store_clients, local.ms02 ? {
    smart_kyc_relays = aws_security_group.kyc_relays[0].id
  } : {})
}

module "kyc_table" {
  source = "../../../../../dynamodb/smart-kyc-onboarding"
  count  = local.ms02 ? 1 : 0

  name = "smart-kyc-onboarding"
}

module "kyc_documents_bucket" {
  source = "../../../modules/kyc-documents-bucket"
  count  = local.ms02 ? 1 : 0

  name = local.kyc_bucket_name
}

module "kyc_relays" {
  source = "../../../modules/smart-kyc-onboarding-relays"
  count  = local.ms02 ? 1 : 0

  name                            = local.name
  environment                     = var.environment
  region                          = var.region
  subnet_ids                      = module.network.private_app_subnet_ids
  security_group_id               = aws_security_group.kyc_relays[0].id
  functions_dir                   = "${path.root}/../../../../../functions"
  table_name                      = module.kyc_table[0].name
  table_arn                       = module.kyc_table[0].arn
  stream_arn                      = module.kyc_table[0].stream_arn
  bucket_name                     = module.kyc_documents_bucket[0].id
  broker_private_ip               = module.messaging[0].private_ip
  rabbitmq_credentials_secret_arn = module.messaging[0].rabbitmq_admin_secret_arn
  kafka_password_secret_arn       = module.messaging[0].kafka_user_secret_arns["smart-kyc-onboarding-service"]
  broker_ca_parameter_name        = "/solidaria/${var.environment}/pki/ca-certificate"
}

resource "aws_lambda_permission" "kyc_documents_s3" {
  count = local.ms02 ? 1 : 0

  statement_id   = "AllowKycDocumentsObjectCreated"
  action         = "lambda:InvokeFunction"
  function_name  = module.kyc_relays[0].s3_upload_function_name
  principal      = "s3.amazonaws.com"
  source_arn     = module.kyc_documents_bucket[0].arn
  source_account = data.aws_caller_identity.certificates.account_id
}

resource "aws_s3_bucket_notification" "kyc_documents" {
  count = local.ms02 ? 1 : 0

  bucket = module.kyc_documents_bucket[0].id

  lambda_function {
    lambda_function_arn = module.kyc_relays[0].s3_upload_function_arn
    events              = ["s3:ObjectCreated:*"]
    filter_prefix       = "files/"
  }

  depends_on = [aws_lambda_permission.kyc_documents_s3]
}

# ---------------------------------------------------------------------------------------------
# Network, compute and registry (KAN-29)
# ---------------------------------------------------------------------------------------------
module "network" {
  source = "../../../modules/network"

  name                 = local.name
  vpc_id               = data.aws_vpc.this.id
  vpc_cidr             = data.aws_vpc.this.cidr_block
  availability_zones   = local.availability_zones
  public_subnet_ids    = local.public_subnet_ids
  session_on           = local.session_on
  nat_gateway_count    = var.nat_gateway_count
  enable_ssm_endpoints = var.platform_slot
  cluster_name         = local.name
}

module "alerting" {
  source = "../../../modules/alerting"

  name                      = local.name
  environment               = var.environment
  slot                      = var.slot
  alert_email               = var.alert_email
  log_retention_days        = var.log_retention_days
  broker_instance_id        = var.platform_slot ? module.messaging[0].instance_id : ""
  create_broker_alarm       = var.platform_slot
  aurora_cluster_identifier = length(var.database_services) > 0 ? module.aurora[0].cluster_identifier : ""
  create_aurora_alarm       = length(var.database_services) > 0
}

module "eks" {
  source = "../../../modules/eks-cluster"

  name                   = local.name
  environment            = var.environment
  slot                   = var.slot
  session_on             = local.session_on
  kubernetes_version     = var.kubernetes_version
  subnet_ids             = module.network.private_app_subnet_ids
  node_security_group_id = aws_security_group.nodes.id
  api_client_security_group_ids = {
    runner  = data.aws_security_group.runner.id
    bastion = module.bastion.security_group_id
  }
  node_instance_types   = var.node_instance_types
  node_desired_size     = var.node_desired_size
  node_min_size         = var.node_min_size
  node_max_size         = var.node_max_size
  system_addon_replicas = var.system_addon_replicas

  # The NAT route must exist before the nodes join; the log group before the control plane.
  depends_on = [module.network, module.alerting]
}

module "ecr" {
  source = "../../../modules/ecr"

  repositories     = toset(concat(var.services, ["web"])) # "web" is the image of the web client (apps/web)
  pull_account_ids = var.promotion_pull_account_ids
}

# ---------------------------------------------------------------------------------------------
# Data stores, secrets and bastion (KAN-30)
# ---------------------------------------------------------------------------------------------
module "bastion" {
  source = "../../../modules/bastion"

  name       = local.name
  vpc_id     = data.aws_vpc.this.id
  subnet_ids = module.network.private_app_subnet_ids
}

module "aurora" {
  source = "../../../modules/aurora"
  count  = length(var.database_services) > 0 ? 1 : 0

  name                      = local.name
  environment               = var.environment
  session_on                = local.session_on
  vpc_id                    = data.aws_vpc.this.id
  subnet_ids                = module.network.private_data_subnet_ids
  client_security_group_ids = local.store_clients
  services                  = var.database_services
  instance_class            = var.aurora_instance_class
  reader_count              = var.aurora_reader_count
}

module "valkey" {
  source = "../../../modules/valkey"
  count  = length(var.cache_services) > 0 ? 1 : 0

  name                      = local.name
  environment               = var.environment
  session_on                = local.session_on
  vpc_id                    = data.aws_vpc.this.id
  subnet_ids                = module.network.private_data_subnet_ids
  client_security_group_ids = local.store_clients
  services                  = var.cache_services
  node_type                 = var.valkey_node_type
  replicas                  = var.valkey_replicas
}

# ---------------------------------------------------------------------------------------------
# Environment CA, directory and brokers (KAN-31, A1 only)
# ---------------------------------------------------------------------------------------------
module "pki" {
  source = "../../../modules/pki"
  count  = var.platform_slot ? 1 : 0

  environment = var.environment
}

module "messaging" {
  source = "../../../modules/messaging"
  count  = var.platform_slot ? 1 : 0

  name                      = local.name
  environment               = var.environment
  session_on                = local.session_on
  vpc_id                    = data.aws_vpc.this.id
  vpc_cidr                  = data.aws_vpc.this.cidr_block
  subnet_id                 = local.public_subnet_ids[0]
  client_security_group_ids = local.broker_clients
  public_client_cidrs       = var.broker_public_client_cidrs
  rabbitmq_jwks_url         = "${module.http_api.api_endpoint}/auth/oauth2/jwks"
  messaging_dir             = local.messaging_dir
  ca_cert_pem               = module.pki[0].ca_cert_pem
  ca_private_key_pem        = module.pki[0].ca_private_key_pem
}

module "directory" {
  source = "../../../modules/directory"
  count  = var.platform_slot ? 1 : 0

  name                            = local.name
  environment                     = var.environment
  session_on                      = local.session_on
  vpc_id                          = data.aws_vpc.this.id
  vpc_cidr                        = data.aws_vpc.this.cidr_block
  subnet_id                       = module.network.private_data_subnet_ids[0]
  ldaps_client_security_group_ids = { nodes = aws_security_group.nodes.id }
  ad_dir                          = local.ad_dir
  ca_cert_pem                     = module.pki[0].ca_cert_pem
  ca_private_key_pem              = module.pki[0].ca_private_key_pem
}

module "n8n" {
  source = "../../../modules/n8n"
  count  = var.platform_slot ? 1 : 0

  name        = local.name
  environment = var.environment
  session_on  = local.session_on
  vpc_id      = data.aws_vpc.this.id
  subnet_id   = module.network.private_app_subnet_ids[0]
  client_security_group_ids = {
    nodes   = aws_security_group.nodes.id
    bastion = module.bastion.security_group_id
  }
}

# ---------------------------------------------------------------------------------------------
# Client entry (KAN-32). The ALB is created by the Ingress of the shared Helm chart; the second
# pass of session-start finds it by the tags of the AWS Load Balancer Controller.
# ---------------------------------------------------------------------------------------------
data "aws_lbs" "ingress" {
  count = local.session_on ? 1 : 0

  tags = {
    "elbv2.k8s.aws/cluster" = local.name
    "ingress.k8s.aws/stack" = local.name
  }
}

data "aws_lb_listener" "ingress_http" {
  count = local.session_on && length(try(data.aws_lbs.ingress[0].arns, [])) > 0 ? 1 : 0

  load_balancer_arn = one(data.aws_lbs.ingress[0].arns)
  port              = 80
}

module "http_api" {
  source = "../../../modules/http-api"

  name                   = local.name
  environment            = var.environment
  vpc_id                 = data.aws_vpc.this.id
  subnet_ids             = module.network.private_app_subnet_ids
  alb_security_group_id  = aws_security_group.alb.id
  alb_listener_arn       = try(data.aws_lb_listener.ingress_http[0].arn, "")
  cors_allow_origins     = var.cors_allow_origins
  throttling_rate_limit  = var.api_throttling_rate_limit
  throttling_burst_limit = var.api_throttling_burst_limit
}

# ---------------------------------------------------------------------------------------------
# Contribution certificates of MS-01 (KAN-67): private bucket encrypted with its own KMS key, read
# only through presigned URLs that the service signs with the node role. The documents carry the
# holder's name, hence a customer managed key.
#
# Learner Lab SCP denies the call that aws_s3_bucket makes on refresh (see modules/s3-bucket), so
# the bucket is created once with the CLI before the first apply:
#   aws s3api create-bucket --bucket solidaria-<env>-a1-certificates-<account-id> --region <region> \
#     --create-bucket-configuration LocationConstraint=<region>   # omit this line in us-east-1
# ---------------------------------------------------------------------------------------------
data "aws_caller_identity" "certificates" {}

resource "aws_kms_key" "certificates" {
  count = local.ms01 ? 1 : 0

  description             = "Contribution certificates of member-management-service (${var.environment})"
  enable_key_rotation     = true
  deletion_window_in_days = 7
}

resource "aws_kms_alias" "certificates" {
  count = local.ms01 ? 1 : 0

  name          = "alias/solidaria-${var.environment}-member-management-certificates"
  target_key_id = aws_kms_key.certificates[0].key_id
}

module "certificates_bucket" {
  source = "../../../modules/s3-bucket"
  count  = local.ms01 ? 1 : 0

  name        = "${local.name}-certificates-${data.aws_caller_identity.certificates.account_id}"
  kms_key_arn = aws_kms_key.certificates[0].arn
}

# ---------------------------------------------------------------------------------------------
# Restricted lists of MS-01 (KAN-69, ADR-081): private bucket with its own KMS key, written through a
# presigned PUT and read only by MS-01. Create it once before the first apply:
#   aws s3api create-bucket --bucket solidaria-<env>-a1-restricted-lists-<account-id> --region <region> \
#     --create-bucket-configuration LocationConstraint=<region>   # omit this line in us-east-1
# ---------------------------------------------------------------------------------------------
resource "aws_kms_key" "restricted_lists" {
  count = local.ms01 ? 1 : 0

  description             = "Restricted lists of member-management-service (${var.environment})"
  enable_key_rotation     = true
  deletion_window_in_days = 7
}

resource "aws_kms_alias" "restricted_lists" {
  count = local.ms01 ? 1 : 0

  name          = "alias/solidaria-${var.environment}-member-management-restricted-lists"
  target_key_id = aws_kms_key.restricted_lists[0].key_id
}

module "restricted_lists_bucket" {
  source = "../../../modules/s3-bucket"
  count  = local.ms01 ? 1 : 0

  name        = "${local.name}-restricted-lists-${data.aws_caller_identity.certificates.account_id}"
  kms_key_arn = aws_kms_key.restricted_lists[0].arn
}

# ---------------------------------------------------------------------------------------------
# Android APK of the mobile client (KAN-77): private bucket written by promote-prod.yml. The APK holds
# only public URLs, so SSE-S3 is enough. .github/scripts/releases-bucket.sh creates the bucket (see
# modules/s3-bucket).
# ---------------------------------------------------------------------------------------------
module "mobile_releases_bucket" {
  source = "../../../modules/s3-bucket"
  count  = var.platform_slot ? 1 : 0

  name = "${local.name}-mobile-releases-${data.aws_caller_identity.certificates.account_id}"
}

# ---------------------------------------------------------------------------------------------
# Settings read by the services and the pipelines (/solidaria/<env>/<service>/...)
# ---------------------------------------------------------------------------------------------
module "service_settings" {
  source = "../../../modules/service-settings"

  environment = var.environment
  parameters = merge(
    var.platform_slot ? {
      for service in var.services : "${service}/kafka/bootstrap-servers" => "${module.messaging[0].private_ip}:9092"
    } : {},
    var.platform_slot ? {
      for service in var.services : "${service}/rabbitmq/endpoint" => "amqps://${module.messaging[0].private_ip}:5671/solidaria"
    } : {},
    var.platform_slot && contains(var.services, "identity-access-service") ? {
      "identity-access-service/ldap/url"         = module.directory[0].ldaps_url
      "identity-access-service/ldap/domain-name" = module.directory[0].domain_name
    } : {},
    local.ms17 ? {
      "identity-access-service/kms/key-arn" = aws_kms_key.ms17[0].arn
    } : {},
    local.ms01 ? {
      "member-management-service/certificates/bucket"     = module.certificates_bucket[0].id
      "member-management-service/restricted-lists/bucket" = module.restricted_lists_bucket[0].id
    } : {},
    local.ms02 ? {
      "smart-kyc-onboarding-service/storage/bucket" = module.kyc_documents_bucket[0].id
    } : {},
  )
  # MS-17 secrets that no other module writes (db: aurora, cache: valkey, kafka/users: messaging).
  secrets = merge(local.ms01 ? {
    "member-management-service/field-encryption-key" = "Keys of MS-01: aesKey (personal data fields) and blindIndexKey, 32 bytes in Base64"
    } : {}, local.ms17 ? {
    "identity-access-service/signing-key" = "ES256 signing key of the authorization server: kid, privateKey (PKCS#8 DER, Base64), publicKey (SPKI DER, Base64)"
    "identity-access-service/clients"     = "Credentials of the M2M client solidaria-services as read by MS-17: services-secret = {bcrypt}<hash>"
    "identity-access-service/m2m-client"  = "Plain credentials of the M2M client solidaria-services for the calling services: clientId, clientSecret"
    "identity-access-service/ldap"        = "Bind account of MS-17 in the staff directory: username, password (set by hand)"
  } : {})
  initial_values = merge(local.ms01 ? {
    "member-management-service/field-encryption-key" = jsonencode({
      aesKey        = base64encode(random_password.ms01_field_key[0].result)
      blindIndexKey = base64encode(random_password.ms01_blind_index_key[0].result)
    })
    } : {}, local.ms17 ? {
    "identity-access-service/signing-key" = local.ms17_signing_key
    "identity-access-service/clients"     = jsonencode({ "services-secret" = "{bcrypt}${bcrypt(random_password.ms17_services_client[0].result, 10)}" })
    "identity-access-service/m2m-client"  = jsonencode({ clientId = "solidaria-services", clientSecret = random_password.ms17_services_client[0].result })
    "identity-access-service/ldap"        = jsonencode({ username = "PENDING", password = "PENDING" })
  } : {})
}

# ---------------------------------------------------------------------------------------------
# Generated MS-01 keys. Written once through service_settings.initial_values; changing them makes
# the stored personal data unreadable, so they are never rotated without re-encrypting it.
# 32 characters each, which is a 256-bit key.
# ---------------------------------------------------------------------------------------------
locals {
  ms01 = contains(var.services, "member-management-service")
}

resource "random_password" "ms01_field_key" {
  count = local.ms01 ? 1 : 0

  length  = 32
  special = false
}

resource "random_password" "ms01_blind_index_key" {
  count = local.ms01 ? 1 : 0

  length  = 32
  special = false
}

# ---------------------------------------------------------------------------------------------
# Generated MS-17 secrets (KAN-51). Written once through service_settings.initial_values; later
# rotations are done by hand (MS-17 README) and Terraform keeps them (ignore_changes).
# The values live in the encrypted, private state bucket, like the Aurora and Valkey passwords.
# ---------------------------------------------------------------------------------------------
locals {
  ms17 = contains(var.services, "identity-access-service")
  ms17_signing_key = local.ms17 ? jsonencode({
    kid = "${var.environment}-${substr(sha256(tls_private_key.ms17_signing[0].public_key_pem), 0, 8)}"
    # PEM body without the BEGIN/END lines and the line breaks = DER in Base64.
    privateKey = replace(tls_private_key.ms17_signing[0].private_key_pem_pkcs8, "/-----[A-Z ]+-----|\\s/", "")
    publicKey  = replace(tls_private_key.ms17_signing[0].public_key_pem, "/-----[A-Z ]+-----|\\s/", "")
  }) : ""
}

resource "tls_private_key" "ms17_signing" {
  count = local.ms17 ? 1 : 0

  algorithm   = "ECDSA"
  ecdsa_curve = "P256"
}

# Envelope key of the personal data that MS-17 encrypts field by field (TOTP secrets).
resource "aws_kms_key" "ms17" {
  count = local.ms17 ? 1 : 0

  description             = "Field encryption of identity-access-service (${var.environment})"
  enable_key_rotation     = true
  deletion_window_in_days = 7
}

resource "aws_kms_alias" "ms17" {
  count = local.ms17 ? 1 : 0

  name          = "alias/solidaria-${var.environment}-identity-access-service"
  target_key_id = aws_kms_key.ms17[0].key_id
}

resource "random_password" "ms17_services_client" {
  count = local.ms17 ? 1 : 0

  length  = 48
  special = false
}

# Values that the workflows and the platform root read (no account ids in workflows).
resource "aws_ssm_parameter" "platform" {
  for_each = merge(var.platform_slot ? { "mobile-releases-bucket" = module.mobile_releases_bucket[0].id } : {}, {
    "cluster-name"           = local.name
    "alb-security-group-id"  = aws_security_group.alb.id
    "node-security-group-id" = aws_security_group.nodes.id
    "vpc-id"                 = data.aws_vpc.this.id
    "http-api-endpoint"      = module.http_api.api_endpoint
    "apps-log-group"         = module.alerting.apps_log_group
  })

  name  = "/solidaria/${var.environment}/${lower(var.slot)}/platform/${each.key}"
  type  = "String"
  value = each.value
}

resource "aws_ssm_parameter" "session_state" {
  name        = "/solidaria/${var.environment}/${lower(var.slot)}/session/state"
  description = "Session state of the slot, read by the deployment workflows and the status endpoint (ADR-106)."
  type        = "String"
  value       = var.session
}
