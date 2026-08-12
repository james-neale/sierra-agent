# AWS deployment

This directory captures the deployed `eu-central-1` demo configuration. It contains no
credentials.

## Runtime flow

```text
Browser --HTTPS--> CloudFront --HTTP from managed origin prefix--> EC2 :80
                                                               |
                                                     Java web container
                                                               |
                                                     PostgreSQL container
                                                               |
                                                    EBS Docker volume
```

The instance has no SSH ingress. AWS Systems Manager provides operational access through the
instance role. At boot, `user-data.sh` installs Docker and registers `sierra-agent.service`.
That service retrieves the OpenAI key JSON and demo password from encrypted SSM parameters,
pulls the private ECR image, starts PostgreSQL, idempotently seeds it, and starts the web app.

Secrets are mounted as read-only files and are not baked into the image or passed as container
environment values.

## Resource inventory

```text
AWS account                 683598612439
Region                      eu-central-1
EC2 instance                i-0cff17916c8e427b0
Elastic IP                  18.157.123.13
ECR repository              sierra-agent-demo
Deployed image              web-v10
Image digest                sha256:a166b119f1fef4605cb309dfc3c9d21da9db4588279231665cb1fd0b27d52131
CloudFront distribution     EBHMYVDEE5CAG
CloudFront URL              https://d3218febzef98z.cloudfront.net
Security group              sg-01c246ed2415846aa
Instance profile            sierra-agent-demo-instance-profile
SSM OpenAI parameter        /sierra-agent-demo/openai-api-key-json
SSM demo password           /sierra-agent-demo/demo-password
```

All created resources carry `Project=sierra-agent-demo` where that AWS resource type supports
tags.

## Updating the image

Build an `linux/amd64` image, push a new immutable tag to the ECR repository, update `IMAGE`
in `/opt/sierra/start.sh`, and restart `sierra-agent.service` through Systems Manager. The
named `sierra-postgres` volume is preserved, and the snapshot import is idempotent.

## Teardown

Remove the CloudFront distribution first, then terminate the EC2 instance and release its
Elastic IP. Finally remove the ECR repository, SSM parameters, security group, instance
profile/role, and their attached policies. Terminating the instance also deletes the encrypted
root volume and all hosted conversation events.
