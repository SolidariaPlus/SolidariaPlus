# n8n

n8n on one EC2 instance of A1 (KAN-89). The image runs in Docker under systemd, with SQLite on the
root volume. The encryption key is generated here and kept in Secrets Manager.

Decision: one EC2 instance in A1, not Elastic Beanstalk in A4, because the Learner Lab limits the
accounts and A1 already holds the other instances. One instance in QA and in Production.

Inputs: `name`, `environment`, `session_on`, `vpc_id`, `subnet_id` (private), `client_security_group_ids`,
`instance_type`, `volume_size`, `n8n_image`. Outputs: `instance_id`, `security_group_id`, `private_ip`,
`encryption_key_secret_arn`.

No public address. Open the editor with a Session Manager port forward to port 5678 of the instance.
The instance stops with `session_on = false` and keeps its volume.
