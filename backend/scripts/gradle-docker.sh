#!/usr/bin/env sh
# Chạy Gradle trong container JDK 25 (không cần cài JDK trên máy).
# Ví dụ: backend/scripts/gradle-docker.sh test
# Mount cả thư mục gốc repo (test hợp đồng OpenAPI ghi vào ../frontend). Cập nhật hợp đồng:
#   UPDATE_OPENAPI=1 backend/scripts/gradle-docker.sh test --tests '*OpenApiContractTest'
set -e
cd "$(dirname "$0")/.."
exec docker run --rm \
  -v "$PWD/..":/workspace -w /workspace/backend \
  -e UPDATE_OPENAPI \
  -v recallo-gradle-cache:/root/.gradle \
  -v /var/run/docker.sock:/var/run/docker.sock \
  -e TESTCONTAINERS_HOST_OVERRIDE=host.docker.internal \
  eclipse-temurin:25-jdk ./gradlew --no-daemon "$@"
