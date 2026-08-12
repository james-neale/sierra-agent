#!/bin/bash
set -euo pipefail

dnf install -y docker
systemctl enable --now docker
mkdir -p /opt/sierra

cat >/opt/sierra/start.sh <<'SCRIPT'
#!/bin/bash
set -euo pipefail

AWS_REGION=eu-central-1
IMAGE=683598612439.dkr.ecr.eu-central-1.amazonaws.com/sierra-agent-demo:web-v10
REGISTRY=683598612439.dkr.ecr.eu-central-1.amazonaws.com

aws ssm get-parameter \
  --region "$AWS_REGION" \
  --name /sierra-agent-demo/openai-api-key-json \
  --with-decryption \
  --query Parameter.Value \
  --output text >/opt/sierra/api_key.json
aws ssm get-parameter \
  --region "$AWS_REGION" \
  --name /sierra-agent-demo/demo-password \
  --with-decryption \
  --query Parameter.Value \
  --output text >/opt/sierra/demo-password
chmod 600 /opt/sierra/api_key.json /opt/sierra/demo-password

aws ecr get-login-password --region "$AWS_REGION" \
  | docker login --username AWS --password-stdin "$REGISTRY"
docker pull "$IMAGE"

docker rm -f sierra-web sierra-db 2>/dev/null || true
docker network inspect sierra-agent >/dev/null 2>&1 \
  || docker network create sierra-agent

docker run -d \
  --name sierra-db \
  --network sierra-agent \
  --restart unless-stopped \
  -v sierra-postgres:/var/lib/postgresql/data \
  -e POSTGRES_DB=sierra \
  -e POSTGRES_USER=sierra \
  -e POSTGRES_PASSWORD=sierra \
  postgres:17.6-alpine

for attempt in $(seq 1 60); do
  if docker exec sierra-db pg_isready -U sierra -d sierra >/dev/null 2>&1; then
    break
  fi
  if [ "$attempt" -eq 60 ]; then
    echo "PostgreSQL did not become ready" >&2
    exit 1
  fi
  sleep 2
done

docker run --rm \
  --network sierra-agent \
  --entrypoint java \
  -e SIERRA_DB_URL=jdbc:postgresql://sierra-db:5432/sierra \
  -e SIERRA_DB_USER=sierra \
  -e SIERRA_DB_PASSWORD=sierra \
  "$IMAGE" \
  -cp /app/app.jar com.sierraoutfitters.agent.utils.seed.SeedEventsApplication

docker run -d \
  --name sierra-web \
  --network sierra-agent \
  --restart unless-stopped \
  -p 80:8080 \
  -e SIERRA_DB_URL=jdbc:postgresql://sierra-db:5432/sierra \
  -e SIERRA_DB_USER=sierra \
  -e SIERRA_DB_PASSWORD=sierra \
  -e SIERRA_DEMO_PASSWORD_FILE=/run/secrets/demo-password \
  -e OPENAI_MODEL=gpt-4.1-mini \
  -e PORT=8080 \
  --mount type=bind,source=/opt/sierra/api_key.json,target=/app/api_key.json,readonly \
  --mount type=bind,source=/opt/sierra/demo-password,target=/run/secrets/demo-password,readonly \
  "$IMAGE"
SCRIPT

chmod 700 /opt/sierra/start.sh

cat >/etc/systemd/system/sierra-agent.service <<'UNIT'
[Unit]
Description=Sierra Outfitters demo agent
After=docker.service network-online.target
Wants=network-online.target
Requires=docker.service

[Service]
Type=oneshot
RemainAfterExit=yes
ExecStart=/opt/sierra/start.sh
ExecStop=/usr/bin/docker rm -f sierra-web sierra-db
TimeoutStartSec=600

[Install]
WantedBy=multi-user.target
UNIT

systemctl daemon-reload
systemctl enable --now sierra-agent.service
