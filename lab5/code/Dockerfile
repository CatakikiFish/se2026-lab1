# 校园二手交易平台 HTTP 服务（软件工程实验五）
#
# 构建：docker build --platform linux/amd64 -t course-api:lab .
# 运行：docker run -d --name course-lab -p 127.0.0.1:8080:8080 \
#         --mount source=course-data,target=/data -e COURSE_BOOTSTRAP_TOKEN course-api:lab
#
# 构建过程不需要联网：Maven 只从随源码提交的 maven-repo/ 读取插件和依赖，
# 两个基础镜像都在课程评测机离线提供的清单中。

# ---------- 第一阶段：离线编译打包 ----------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
# 依赖层：离线仓库和 pom.xml 不变时，只改业务代码可以直接复用这一层的缓存
COPY maven-repo/ /build/maven-repo/
COPY pom.xml ./
COPY src/main/ src/main/
# -Dserver 关闭开发用的 dev 配置（测试依赖、代码风格检查、覆盖率），测试在本机和 CI 中运行
RUN mvn --offline --batch-mode --quiet -Dserver -Dmaven.test.skip=true \
        -Dmaven.repo.local=/build/maven-repo package

# ---------- 第二阶段：运行镜像，只包含 JRE 和打好的 jar ----------
FROM eclipse-temurin:21-jre
WORKDIR /app
ENV PORT=8080 \
    CAMPUS_MARKET_DB=/data/campus-market.db
# 用普通用户运行服务；/data 是数据目录，交给该用户写入
RUN useradd --create-home --uid 10001 appuser \
    && mkdir -p /data \
    && chown appuser:appuser /data
COPY --from=build /build/target/campus-market-1.0.0.jar /app/campus-market.jar
USER appuser
VOLUME ["/data"]
EXPOSE 8080
CMD ["java", "-XX:MaxRAMPercentage=50", "-XX:+UseSerialGC", "-XX:+ExitOnOutOfMemoryError", \
     "-cp", "/app/campus-market.jar", "com.campusmarket.api.ApiServer"]
