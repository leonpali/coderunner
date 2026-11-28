FROM rust:1.91-slim-bookworm

RUN groupadd --gid 10001 runner \
 && useradd --uid 10001 --gid 10001 --no-create-home --shell /usr/sbin/nologin runner

COPY run.sh /usr/local/bin/run.sh
RUN chmod 0555 /usr/local/bin/run.sh

# The root filesystem is mounted read-only; /tmp is the only writable location.
ENV HOME=/tmp \
    TMPDIR=/tmp \
    RUN_TIMEOUT=10 \
    COMPILE_TIMEOUT=30

USER 10001:10001
WORKDIR /tmp
ENTRYPOINT ["/usr/local/bin/run.sh"]
