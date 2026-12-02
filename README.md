# Coderunner

Compile and run untrusted programs through a web page or a REST API. Supported languages: Rust, C, Java.

- **backend/**: Quarkus service. It serves the web page at `/` and the REST API, and starts one sandboxed run per submission.
- **runners/**: one Docker image per language. Each compiles the sources in `/code` and runs the result.
- **k8s/**: Kustomize manifests for the API, RBAC and the isolated sandbox namespace.

```
browser ──HTTP──▶ backend (ns: coderunner)
                   │ job queue (in memory)
                   │ creates ConfigMap (entry file, other sources, stdin.txt) + Job
                   ▼
                 <language>-runner Job (ns: coderunner-sandbox)
                   no network · read-only root · non-root · CPU/mem/time limits
                   │ logs + exit code
                   ▼
                 backend ──▶ job result, fetched by polling
```

## Project layout

```
backend/
  pom.xml
  src/main/java/com/coderunner/
    api/
      JobResource.java                  # async API: submit, then poll by job ID
      RunResource.java                  # sync API: blocks until the run is done
      LanguageResource.java             # GET /api/v1/languages, read by the web page
    jobs/JobService.java                # in-memory job queue and worker pool
    model/                              # requests, results, job states, Language
    config/RunnerConfig.java            # coderunner.* settings
    executor/
      CodeExecutor.java                 # sandbox abstraction
      ExecutorProducer.java             # picks the executor from coderunner.executor
      KubernetesJobExecutor.java        # production: one Kubernetes Job per run
      DockerExecutor.java               # local dev: docker run
  src/main/resources/
    application.properties
    META-INF/resources/                 # web page (index.html, app.js, app.css)
  src/main/docker/Dockerfile.jvm
  src/test/java/...                     # unit tests (*Test) and integration tests (*IT)
runners/                                # Docker build context for every runner image
  lib/common.sh                         # time limits + exit-code contract, shared by all runners
  rust/Dockerfile, rust/run.sh
  c/Dockerfile, c/run.sh
  java/Dockerfile, java/run.sh
k8s/
  base/                                 # namespaces, RBAC, NetworkPolicy, quota, Deployment
  overlays/dev/                         # 1 replica, locally built images
  kind/calico-cluster.yaml              # local kind cluster with Calico instead of kindnet
examples/
  rust/                                 # sample programs to upload, see examples/README.md
  c/
  java/
  hello.json                            # request body for POST /api/v1/run
```

## Prerequisites

JDK 17+, Docker, and kubectl with a local cluster (Docker Desktop Kubernetes, kind or minikube).

## Local development (Docker executor)

```sh
docker build -t coderunner/rust-runner:latest -f runners/rust/Dockerfile runners/
docker build -t coderunner/c-runner:latest -f runners/c/Dockerfile runners/
docker build -t coderunner/java-runner:latest -f runners/java/Dockerfile runners/
cd backend
./mvnw quarkus:dev               # dev profile uses coderunner.executor=docker
```

Open http://localhost:8080. Pick a language, drop source files onto the page or click **Choose files**, then click **Upload & run**. The page shows the job ID right away and fills in the result when the job is done.

Swagger UI: http://localhost:8080/q/swagger-ui

## API

### Async jobs (used by the web page)

```sh
curl -i -X POST localhost:8080/api/v1/jobs -H "Content-Type: application/json" \
  -d '{"language": "rust", "files": {"main.rs": "mod greet;\nfn main() { greet::hi(); }", "greet.rs": "pub fn hi() { println!(\"hi\"); }"}, "stdin": ""}'
# 202 Accepted, Location: /api/v1/jobs/<id>
# {"id": "<id>", "state": "QUEUED", ...}

curl localhost:8080/api/v1/jobs/<id>
# {"id": "<id>", "state": "FINISHED", "submittedAt": "...", "finishedAt": "...",
#  "result": {"status": "SUCCESS", "exitCode": 0, "stdout": "hi\n", "stderr": "", "durationMs": 3120}}
```

- `language` is one of the ids from `GET /api/v1/languages` (currently `rust`, `c` and `java`). It defaults to `rust` when omitted.
- `files` maps file names to source code. A single file is the entry point, whatever its name. With several files, the language's entry file (`main.rs` for Rust, `main.c` for C, `Main.java` for Java) is the entry point and the others are written next to it. Subdirectories aren't supported.
- `state` goes from `QUEUED` to `RUNNING` to `FINISHED`. `result` is set once the job is `FINISHED`.
- Responses: `400` for invalid uploads (with an `error` message), `404` for unknown or expired jobs, `503` when the queue is full.

### Synchronous run

```sh
curl -X POST localhost:8080/api/v1/run -H "Content-Type: application/json" -d @examples/hello.json
```

Blocks until the run is done and returns the result directly. The body is `{"language": ..., "code": ..., "stdin": ..., "modules": {...}}`, where `code` is the entry point and `modules` are the other files.

### Languages

```sh
curl localhost:8080/api/v1/languages
# [{"id": "rust", "name": "Rust", "entryFile": "main.rs", "extensions": [".rs"]},
#  {"id": "c", "name": "C", "entryFile": "main.c", "extensions": [".c", ".h"]},
#  {"id": "java", "name": "Java", "entryFile": "Main.java", "extensions": [".java"]}]
```

## Deploy to Kubernetes

### Local cluster (kind + Calico)

Use Calico so the sandbox NetworkPolicy is reliably enforced. Requires [kind](https://kind.sigs.k8s.io/) (`winget install Kubernetes.kind`).

```sh
kind create cluster --name coderunner --config k8s/kind/calico-cluster.yaml
kubectl apply -f https://raw.githubusercontent.com/projectcalico/calico/v3.33.1/manifests/calico.yaml
kubectl -n kube-system rollout status ds/calico-node --timeout=300s
```

### Build and deploy

```sh
docker build -t coderunner/rust-runner:latest -f runners/rust/Dockerfile runners/
docker build -t coderunner/c-runner:latest -f runners/c/Dockerfile runners/
docker build -t coderunner/java-runner:latest -f runners/java/Dockerfile runners/
cd backend && ./mvnw package -Dquarkus.container-image.build=true && cd ..
kind load docker-image coderunner/rust-runner:latest coderunner/backend:latest --name coderunner
kind load docker-image coderunner/c-runner:latest --name coderunner
kind load docker-image coderunner/java-runner:latest --name coderunner
kubectl apply -k k8s/overlays/dev
kubectl -n coderunner port-forward svc/coderunner-backend 8080:80
```

On Docker Desktop's built-in Kubernetes, `kind load` doesn't work. Import the images into the node instead:

```sh
docker save coderunner/rust-runner:latest | docker exec -i desktop-control-plane ctr -n k8s.io images import --all-platforms -
docker save coderunner/c-runner:latest    | docker exec -i desktop-control-plane ctr -n k8s.io images import --all-platforms -
docker save coderunner/java-runner:latest | docker exec -i desktop-control-plane ctr -n k8s.io images import --all-platforms -
docker save coderunner/backend:latest     | docker exec -i desktop-control-plane ctr -n k8s.io images import --all-platforms -
```

## Testing

```sh
cd backend
./mvnw test      # unit tests, no Docker needed
./mvnw verify    # + integration tests that run real Rust, C and Java programs
```

The integration tests (`*IT`) run the same cases against both executors. Each suite is skipped when its environment is missing:

- `DockerExecutorIT` needs `docker` on the PATH and the `coderunner/rust-runner:latest` image built.
- `CDockerExecutorIT` needs `docker` on the PATH and the `coderunner/c-runner:latest` image built.
- `JavaDockerExecutorIT` needs `docker` on the PATH and the `coderunner/java-runner:latest` image built.
- `KubernetesJobExecutorIT` needs the current kubeconfig context to reach a cluster where `k8s/` is deployed and the runner image is loaded. After changing `runners/`, rebuild the image and load it into the cluster again. Its network test only passes on a cluster that enforces NetworkPolicy.

## Configuration

| Property | Env var | Default |
|---|---|---|
| `coderunner.executor` | `CODERUNNER_EXECUTOR` | `kubernetes` (`docker` in dev/test) |
| `coderunner.images.<language>` | `CODERUNNER_IMAGES_<LANGUAGE>` | `coderunner/rust-runner:latest` for `rust`, `coderunner/c-runner:latest` for `c`, `coderunner/java-runner:latest` for `java`. Every language needs one, or startup fails. |
| `coderunner.timeout` | `CODERUNNER_TIMEOUT` | `10s` (program run time) |
| `coderunner.compile-timeout` | `CODERUNNER_COMPILE_TIMEOUT` | `30s` |
| `coderunner.memory-limit` | `CODERUNNER_MEMORY_LIMIT` | `256Mi` |
| `coderunner.cpu-limit` | `CODERUNNER_CPU_LIMIT` | `1` |
| `coderunner.kubernetes.namespace` | `CODERUNNER_KUBERNETES_NAMESPACE` | `coderunner-sandbox` |
| `coderunner.jobs.max-concurrent` | `CODERUNNER_JOBS_MAX_CONCURRENT` | `4` (runs at the same time per pod) |
| `coderunner.jobs.max-queued` | `CODERUNNER_JOBS_MAX_QUEUED` | `50` (more submissions get `503`) |
| `coderunner.jobs.retention` | `CODERUNNER_JOBS_RETENTION` | `15m` (how long finished results stay available) |
| `coderunner.security.allowed-origins` | `CODERUNNER_SECURITY_ALLOWED_ORIGINS` | none (comma-separated extra origins allowed to `POST`) |

## Adding a language

1. Add an entry to `backend/src/main/java/com/coderunner/model/Language.java`: id, display name, entry file, extensions. `LanguageTest` checks every entry.
2. Add `runners/<id>/Dockerfile` and `runners/<id>/run.sh`, copying the Rust ones. `run.sh` sources `common.sh`, calls `require_source` on the entry file, then `compile_step <compiler...>` and `run_step <program...>`. Keep the user `10001`, `HOME=/tmp` and the read-only-root assumptions.
3. Set `coderunner.images.<id>` in `application.properties` and `CODERUNNER_IMAGES_<ID>` in `k8s/base/backend.yaml`.
4. Add an integration test that runs a real program through `DockerExecutor`, plus examples under `examples/<id>/`.

The web page lists languages from the API, so it needs no change.

## Runner exit codes

| Code | Status |
|---|---|
| 0 | `SUCCESS` |
| 100 | `COMPILE_ERROR` |
| 124 | `TIMEOUT` |
| other | `RUNTIME_ERROR` (137 = killed or out of memory; 101 = Rust panic; 139 = segfault, 134 = abort; 1 = uncaught Java exception, including `OutOfMemoryError`) |

The contract lives in `runners/lib/common.sh`. Runners call `compile_step` and `run_step` from it instead of handling timeouts themselves.

## Security

The submitted code is untrusted by design. It is contained by the sandbox (no network, read-only root, non-root user, resource and time limits). The API and web page add these layers:

| Threat | Protection |
|---|---|
| CSRF | `POST` requests from a browser must come from the page's own origin (`Origin` / `Sec-Fetch-Site` check in `CsrfFilter`). The API only accepts `application/json`, which HTML forms can't send, and Quarkus doesn't grant CORS. Clients without these headers, like curl, aren't CSRF-capable and are allowed. |
| XSS | The page only writes text with `textContent`. A strict Content-Security-Policy allows scripts and styles from the same origin only, with no inline code. Program output is always shown as text. |
| Clickjacking | `frame-ancestors 'none'` and `X-Frame-Options: DENY`. |
| Command injection | The Docker executor passes arguments as a list, with no shell. Code and stdin go into files, never into command lines. |
| Path traversal | File names must be an identifier plus one of the language's extensions (`[A-Za-z_][A-Za-z0-9_]*` + `.rs` for Rust, `.c`/`.h` for C). A `RunRequest` with any other name can't be constructed, so it can't reach an executor. |
| Unexpected input | Unknown JSON fields, duplicate file names, numbers or booleans in place of text, trailing content and control characters (except tab, CR and LF) are rejected with `400`. Job IDs must be UUIDs. Size limits apply to every field and to the body (256 KB). |
| Resource exhaustion | The async and sync endpoints share one bounded worker pool and queue (`503` when full). |
| Information leaks | Internal errors return a generic message; details go to the server log only. API responses are sent with `Cache-Control: no-store`. |

Behind a reverse proxy that changes the `Host` header, set `coderunner.security.allowed-origins` to the public origin, for example `https://runner.example.com`. Otherwise the browser's requests are rejected as cross-site.

There's no authentication: anyone who can reach the service can run code. Put it behind an authenticating proxy or add Quarkus OIDC before exposing it publicly. Swagger UI (`/q/swagger-ui`) is enabled in all environments, and HSTS has to be set by the TLS-terminating proxy.

## Current limitations and next steps

- Rust programs are built with plain `rustc` from `main.rs` plus flat module files, with no Cargo dependencies. To allow crates, pre-vendor a fixed set into the runner image, because the sandbox has no network access.
- C programs are built with `gcc -std=gnu17 -O2 -Wall -I/code /code/*.c -lm`: every `.c` file is compiled and linked, and only libc and libm are available. Compiler warnings appear at the top of stdout. A single uploaded `.h` file is written as `main.c`, so it fails to link without a `main` (`COMPILE_ERROR`).
- Java programs are compiled with plain `javac` (JDK 25), with no Maven dependencies and no packages: every class must be in the default package. The program starts from class `Main`. A single upload is saved as `Main.java`, so if it declares another public class, the runner renames the file to match and runs that class (a lone non-public class works too). The heap is capped at 60% of the memory limit, so running out of memory ends in `OutOfMemoryError` (exit 1) rather than an OOM kill.
- Jobs are kept in memory in the pod that received them. They're lost on restart, and with several replicas a client has to keep polling the same pod. The Service uses `sessionAffinity: ClientIP` for this, which doesn't help behind proxies that hide the client IP. For more scale or durability, move the queue and results to a shared store such as Redis.
- The Kubernetes executor returns stdout and stderr together as one stream.
- For stronger isolation, run sandbox pods under gVisor or Kata using a `RuntimeClass`.
- The NetworkPolicy only takes effect with a CNI that enforces it, such as Calico or Cilium. Docker Desktop's built-in Kubernetes enforces it only when the `nfnetlink_queue` kernel module happens to be loaded. Both outcomes were observed, so don't rely on it. `networkIsUnreachable` in the integration tests fails when the policy isn't enforced. The Docker executor (`--network none`) is always isolated.
