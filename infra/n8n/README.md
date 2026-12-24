# n8n

Workflows of n8n, versioned as JSON in `workflows/`. n8n runs locally with
`docker compose --profile automation up -d n8n` (http://localhost:5678) and in AWS on the EC2
instance of `infra/terraform/modules/n8n`, reached with a Session Manager port forward to 5678.

Load a workflow: in the editor, Import from file, then switch it to Active. The CLI import
(`n8n import:workflow`) does not create the version that activation needs.

| Workflow                    | Purpose                                                                                                                                 |
| --------------------------- | --------------------------------------------------------------------------------------------------------------------------------------- |
| `alertmanager-webhook.json` | Receives an Alertmanager webhook at `/webhook/alertmanager` and answers a one-line summary. The notification channel is added after it. |
