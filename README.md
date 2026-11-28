# Coderunner

Compile and run untrusted Rust programs through a REST API.

- **backend/**: Quarkus service. It exposes `POST /api/v1/run` and starts one sandboxed run per request.
- **runner-image/**: Docker image with the Rust toolchain. It compiles `/code/main.rs` and runs the result.
- **k8s/**: Kustomize manifests for the API, RBAC and the isolated sandbox namespace.

```
client ──HTTP──▶ backend (ns: coderunner)
                   │ creates ConfigMap (main.rs, stdin.txt) + Job
                   ▼
                 rust-runner Job (ns: coderunner-sandbox)
                   no network · read-only root · non-root · CPU/mem/time limits
                   │ logs + exit code
                   ▼
                 backend ──▶ RunResult JSON
```

## Project layout

```
backend/
  pom.xml
  src/main/java/com/coderunner/
    api/RunResource.java                # REST endpoint
    model/                              # RunRequest, RunResult, RunStatus
    config/RunnerConfig.java            # coderunner.* settings
    executor/
      CodeExecutor.java                 # sandbox abstraction
      ExecutorProducer.java             # picks the executor from coderunner.executor
      KubernetesJobExecutor.java        # production: one Kubernetes Job per run
      DockerExecutor.java               # local dev: docker run
  src/main/resources/application.properties
  src/main/docker/Dockerfile.jvm
  src/test/java/...                     # REST tests with a mocked executor
runner-image/
  Dockerfile
  run.sh                                # compile + run; exit-code contract below
k8s/
  base/                                 # namespaces, RBAC, NetworkPolicy, quota, Deployment
  overlays/dev/                         # 1 replica, locally built images
examples/hello.json
```

## Prerequisites

JDK 17+, Docker, and kubectl with a local cluster (Docker Desktop Kubernetes, kind or minikube).

## Local development (Docker executor)

```sh
docker build -t coderunner/rust-runner:latest runner-image/
cd backend
./mvnw quarkus:dev               # dev profile uses coderunner.executor=docker
```

```sh
curl -X POST localhost:8080/api/v1/run -H "Content-Type: application/json" -d @examples/hello.json
```

Swagger UI: http://localhost:8080/q/swagger-ui

## Deploy to Kubernetes

```sh
docker build -t coderunner/rust-runner:latest runner-image/
cd backend && ./mvnw package -Dquarkus.container-image.build=true && cd ..
# Docker Desktop (kind-based) does not see locally built images; import them into the node:
#   docker save coderunner/rust-runner:latest | docker exec -i desktop-control-plane ctr -n k8s.io images import --all-platforms -
#   docker save coderunner/backend:latest     | docker exec -i desktop-control-plane ctr -n k8s.io images import --all-platforms -
# kind:     kind load docker-image coderunner/backend:latest coderunner/rust-runner:latest
# minikube: minikube image load coderunner/backend:latest coderunner/rust-runner:latest
kubectl apply -k k8s/overlays/dev
kubectl -n coderunner port-forward svc/coderunner-backend 8080:80
```

## Testing

```sh
cd backend
./mvnw test      # unit tests, no Docker needed
./mvnw verify    # + integration tests that run real Rust programs
```

The integration tests (`*IT`) run the same cases against both executors. Each suite is skipped when its environment is missing:

- `DockerExecutorIT` needs `docker` on the PATH and the `coderunner/rust-runner:latest` image built.
- `KubernetesJobExecutorIT` needs the current kubeconfig context to reach a cluster where `k8s/` is deployed and the runner image is loaded. After changing `runner-image/`, rebuild the image and load it into the cluster again.

## Configuration

| Property | Env var | Default |
|---|---|---|
| `coderunner.executor` | `CODERUNNER_EXECUTOR` | `kubernetes` (`docker` in dev/test) |
| `coderunner.image` | `CODERUNNER_IMAGE` | `coderunner/rust-runner:latest` |
| `coderunner.timeout` | `CODERUNNER_TIMEOUT` | `10s` (program run time) |
| `coderunner.compile-timeout` | `CODERUNNER_COMPILE_TIMEOUT` | `30s` |
| `coderunner.memory-limit` | `CODERUNNER_MEMORY_LIMIT` | `256Mi` |
| `coderunner.cpu-limit` | `CODERUNNER_CPU_LIMIT` | `1` |
| `coderunner.kubernetes.namespace` | `CODERUNNER_KUBERNETES_NAMESPACE` | `coderunner-sandbox` |

## Runner exit codes

| Code | Status |
|---|---|
| 0 | `SUCCESS` |
| 100 | `COMPILE_ERROR` |
| 124 | `TIMEOUT` |
| other | `RUNTIME_ERROR` (101 = panic, 137 = killed or out of memory) |

## Current limitations and next steps

- Programs are a single file built with plain `rustc`, with no Cargo dependencies. To allow crates, pre-vendor a fixed set into the runner image, because the sandbox has no network access.
- Runs are synchronous. For heavy load, add a queue and async job IDs, for example Kafka or Redis with `GET /run/{id}`.
- The Kubernetes executor returns stdout and stderr together as one stream.
- For stronger isolation, run sandbox pods under gVisor or Kata using a `RuntimeClass`.
- The NetworkPolicy only takes effect with a CNI that enforces it, such as Calico or Cilium. **Docker Desktop's Kubernetes does not enforce it** (tested): the WSL2 kernel lacks `nfnetlink_queue`, so sandboxed code there can reach the internet and the API server. The Docker executor (`--network none`) is isolated.
