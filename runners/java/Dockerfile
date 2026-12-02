# Build from the runners/ directory so the shared script is in the context:
#   docker build -t coderunner/java-runner:latest -f runners/java/Dockerfile runners/
FROM eclipse-temurin:25-jdk-noble

RUN groupadd --gid 10001 runner \
 && useradd --uid 10001 --gid 10001 --no-create-home --shell /usr/sbin/nologin runner

COPY lib/common.sh /usr/local/lib/coderunner/common.sh
COPY java/run.sh /usr/local/bin/run.sh
RUN chmod 0444 /usr/local/lib/coderunner/common.sh && chmod 0555 /usr/local/bin/run.sh

# The root filesystem is mounted read-only; /tmp is the only writable location.
ENV HOME=/tmp \
    TMPDIR=/tmp \
    RUN_TIMEOUT=10 \
    COMPILE_TIMEOUT=30

USER 10001:10001
WORKDIR /tmp
ENTRYPOINT ["/usr/local/bin/run.sh"]
