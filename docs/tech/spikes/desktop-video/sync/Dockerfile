FROM debian:trixie-slim@sha256:110eb7328fd5fe79e6ffe98b9049db1d444f645f6978f5b3575aefdf998d4dea
RUN apt-get update && DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends \
    openjdk-25-jre-headless libvlc5 vlc-plugin-base libseccomp2 python3
COPY restrict.py /restrict.py
ENTRYPOINT ["/usr/bin/timeout", "45", "/usr/bin/python3", "-IB", "/restrict.py"]
