#!/usr/bin/env sh
# 在能联网的电脑上运行一次，把镜像构建需要的 Maven 插件和依赖下载到 maven-repo/。
# 下载用的镜像和 Dockerfile 第一阶段相同，执行的也是同一条打包命令，因此 maven-repo/
# 中恰好包含离线构建要用到的全部文件。之后的 docker build 不再需要联网。
set -eu
cd "$(dirname "$0")"
mkdir -p maven-repo
docker run --rm --platform linux/amd64 --user "$(id -u):$(id -g)" \
  -e HOME=/tmp -e MAVEN_CONFIG=/tmp/.m2 \
  -v "$PWD:/src:ro" -v "$PWD/maven-repo:/repo" -w /tmp \
  maven:3.9-eclipse-temurin-21 \
  sh -c 'mkdir -p /tmp/build && cp -r /src/pom.xml /src/src /tmp/build/ && cd /tmp/build \
         && mvn --batch-mode --quiet -Dserver -Dmaven.test.skip=true \
                -Dmaven.repo.local=/repo package'
# 下载记录中的时间戳等文件离线构建用不到
find maven-repo -name '*.lastUpdated' -delete
find maven-repo -name 'resolver-status.properties' -delete
du -sh maven-repo
