variable "DOCKERHUB_USERNAME" {
  default = "ticksy-local"
}

variable "COMMIT_SHA" {
  default = "local"
}

group "default" {
  targets = ["backend", "ingress", "admin-client-service", "patroni-pg16"]
}

target "_publish-settings" {
  platforms = ["linux/amd64"]
  labels = {
    "org.opencontainers.image.revision" = COMMIT_SHA
  }
}

target "backend" {
  inherits = ["_publish-settings"]
  matrix = {
    service = ["auth-service", "user-service", "ticket-service", "queue-service",
      "admin-service", "audit-service", "support-service", "payment-gateway-service"]
  }
  name       = service
  context    = "."
  dockerfile = "infra/production/Dockerfile"
  args       = { SERVICE = service }
  tags       = ["${DOCKERHUB_USERNAME}/ticksy-${service}:sha-${COMMIT_SHA}"]
}

target "ingress" {
  inherits   = ["_publish-settings"]
  context    = "."
  dockerfile = "infra/production/web.Dockerfile"
  target     = "ingress"
  tags       = ["${DOCKERHUB_USERNAME}/ticksy-ingress:sha-${COMMIT_SHA}"]
}

target "admin-client-service" {
  inherits   = ["_publish-settings"]
  context    = "."
  dockerfile = "infra/production/web.Dockerfile"
  target     = "admin-client"
  tags       = ["${DOCKERHUB_USERNAME}/ticksy-admin-client-service:sha-${COMMIT_SHA}"]
}

target "patroni-pg16" {
  inherits = ["_publish-settings"]
  context  = "infra/production/ticket-db"
  tags     = ["${DOCKERHUB_USERNAME}/ticksy-patroni-pg16:sha-${COMMIT_SHA}"]
}
