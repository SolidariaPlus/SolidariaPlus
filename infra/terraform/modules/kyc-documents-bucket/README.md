# KYC document bucket

The bucket follows the existing S3 module's Learner Lab convention: create the bucket once with
the AWS CLI, then let Terraform manage its private access controls, encryption, versioning and
lifecycle configuration. Object Lock is intentionally not enabled.

The caller supplies a unique bucket name and wires the S3 notification to the S3 relay Lambda.
Current object versions and noncurrent versions expire after 120 days.

For the A1 environment roots, create `kyc-documents-qa` in `us-west-2` or
`kyc-documents-prod` in `us-east-1` before the first apply. Omit
`--create-bucket-configuration` in `us-east-1`; in other regions use
`--create-bucket-configuration LocationConstraint=<region>`.
