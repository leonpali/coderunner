# CLAUDE.md

Coderunner compiles and runs untrusted Rust, C and Java programs in a sandbox. It has a Quarkus backend (Java 17, `backend/`) with a REST API and a static web page, one runner image per language (`runners/`), and Kustomize manifests (`k8s/`). See README.md for the API, deployment, configuration and security model. This file covers what isn't obvious from it.

## Commands

Run Maven from `backend/`.

```sh
./mvnw test                     # 137 unit tests, no Docker needed
./mvnw verify -DargLine="-Djava.io.tmpdir=$HOME/.cache/coderunner-it-tmp"   # + integration tests
./mvnw verify -Dtest=NoUnit -Dsurefire.failIfNoSpecifiedTests=false -Dit.test='C*IT' -DargLine=...   # one IT group
```

Build runner images from the `runners/` directory, because they copy the shared `lib/common.sh`:

```sh
docker build -t coderunner/<lang>-runner:latest -f runners/<lang>/Dockerfile runners/
```

## Environment gotchas

- **Docker Desktop on this machine doesn't share `/tmp` with containers.** `DockerExecutor` stages sources in the JVM temp dir, so without the `-Djava.io.tmpdir` under `$HOME` every Docker IT fails with exit 125 "mounts denied". `quarkus:dev` with the Docker executor hits the same problem.
- **Integration tests skip themselves** when their environment is missing: Docker ITs need the runner image built, and Kubernetes ITs need the `coderunner-sandbox` namespace reachable through the current kubeconfig context.
- **Kubernetes ITs need the images inside the node.** After rebuilding a runner, re-import it: `docker save coderunner/<lang>-runner:latest | docker exec -i desktop-control-plane ctr -n k8s.io images import --all-platforms -` (use `kind load` on kind).
- **`networkIsUnreachable` fails intermittently on Docker Desktop Kubernetes.** Its kindnet CNI doesn't reliably enforce NetworkPolicy. That's the cluster, not a regression. Don't weaken the test; it passes on kind + Calico (see README).
- **Only one test run may use the cluster at a time.** `KubernetesTestCluster.assertNoLeftovers` fails on any coderunner Job in the namespace, including another run's. When running tests in parallel (e.g. several worktrees), wrap them in `flock $HOME/.cache/coderunner-k8s.lock ./mvnw verify ...`.
- Agent worktrees live in `.claude/worktrees/` (excluded in `.git/info/exclude`). Don't `git add -A` them into the main repo. New worktrees may start from an old commit, so check the base before working.

## Architecture

- **Request flow:** `JobResource` (async, poll by ID) and `RunResource` (sync) both go through `JobService`, which has a bounded in-memory queue and worker pool. `CodeExecutor` runs each job, and `ExecutorProducer` picks `KubernetesJobExecutor` (prod: ConfigMap + Job per run) or `DockerExecutor` (dev/test: `docker run`) from `coderunner.executor`.
- **Languages:** the `Language` enum (`model/Language.java`) holds each language's id, display name, entry file and extensions. A request's `language` defaults to `rust`. File names must be an identifier plus one of the language's extensions, so they can't be paths. A `RunRequest` validates this on construction, so an invalid one never reaches an executor.
- **Executor contract:** the backend writes the entry point as the language's `entryFile`, other sources next to it, and `stdin.txt`, all read-only at `/code`. `/tmp` is the only writable path, and the program runs as uid 10001 with no network.
- **Runners:** `run.sh` sources `runners/lib/common.sh` and calls `require_source`, `compile_step <compiler...>` and `run_step <program...>`. `common.sh` owns timeouts and the exit-code contract (0 success, 100 compile error, 124 timeout, otherwise the program's own code), which `RunStatus.fromExitCode` maps. Runners don't handle timeouts themselves.
- **Frontend:** the web page (`backend/src/main/resources/META-INF/resources/`) builds its language list from `GET /api/v1/languages`, so adding a language needs no frontend change. The page only writes text with `textContent`, under a strict CSP with no inline scripts or styles.
- **Kubernetes output:** `KubernetesJobExecutor` returns stderr merged into stdout, and `stderr` is always "".

## Adding a language

Follow "Adding a language" in README.md: an enum entry, `runners/<id>/`, `coderunner.images.<id>` in `application.properties` and `CODERUNNER_IMAGES_<ID>` in `k8s/base/backend.yaml`, examples, and tests. Startup fails if a language has no image configured. `LanguageTest` checks every enum entry automatically.

Integration tests follow one pattern per language: an abstract `<Lang>ExecutorContractIT` with executor-agnostic cases, extended by `<Lang>DockerExecutorIT` (adds Docker-only cases such as stderr separation) and `<Lang>KubernetesJobExecutorIT` (uses `KubernetesTestCluster`). Rust's are `ExecutorContractIT`, `DockerExecutorIT` and `KubernetesJobExecutorIT`. Contract cases must check `output(result)` (stdout + stderr) wherever stderr may be involved, because Kubernetes merges the streams. Register the image in `TestRunnerConfig.images()`.

## Conventions

- **Comments only where they explain a non-obvious why.** Don't restate the code or duplicate the README.
- **Records, compact constructors and switch expressions** in the Java code, matching the existing style.
- **Runner scripts:** POSIX `sh` with `set -u`, no bashisms. `.gitattributes` forces LF on `*.sh`, Dockerfiles and `mvnw`.
- **Input handling is strict on purpose:** `StrictJsonCustomizer` rejects unknown fields, duplicate keys and type coercion, `@PlainText` rejects control characters, and `CsrfFilter` checks Origin and Sec-Fetch-Site. Keep new request fields under the same rules and add cases to `SecurityTest`.
- **Commit and push only when asked.** Commits end with the `Co-Authored-By` attribution line.
