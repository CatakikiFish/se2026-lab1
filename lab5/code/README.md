# 校园二手交易平台（HTTP 服务 + 桌面版）

软件工程实验五：在实验三、四的桌面程序基础上，把业务逻辑与界面分开，增加一个按课程公共约定
（`common-v1`，项目标识 `market`）提供的 HTTP 服务，并用 Docker 离线构建和运行。
桌面界面和 HTTP 接口调用的是同一套业务服务（`service/`）和同一个数据库结构。

- 语言与运行环境：Java 21
- 构建工具：Maven 3.9（项目自带 Maven Wrapper）；镜像构建只使用随包提交的离线仓库 `maven-repo/`
- HTTP 服务：JDK 自带的 `com.sun.net.httpserver`，JSON 解析与校验为自行实现，没有引入 Web 框架
- 数据库：SQLite，容器中保存在 `/data/campus-market.db`（数据卷）
- 密码存储：SHA-256 摘要后再做 BCrypt（工作因子 10），避免 BCrypt 只取前 72 字节的问题
- 测试：JUnit 5，共 282 个用例（实验五新增 103 个，含启动真实 HTTP 服务的端到端测试）

## 用 Docker 构建和运行

基础镜像 `maven:3.9-eclipse-temurin-21`（构建）和 `eclipse-temurin:21-jre`（运行）都在课程评测机的离线镜像清单中。
构建时不访问网络：

```bash
docker build --platform linux/amd64 --network=none -t course-api:lab .

export COURSE_BOOTSTRAP_TOKEN="$(python3 -c 'import secrets; print(secrets.token_urlsafe(32))')"
docker run -d --name course-lab -p 127.0.0.1:8080:8080 \
  --mount source=course-data,target=/data -e COURSE_BOOTSTRAP_TOKEN course-api:lab
curl -i --retry 5 --retry-connrefused http://127.0.0.1:8080/v1/ready
```

服务监听 `0.0.0.0:8080`，环境变量：

| 变量 | 作用 | 默认值 |
| --- | --- | --- |
| `COURSE_BOOTSTRAP_TOKEN` | 初始化令牌，只用于 `POST /v1/bootstrap`；未设置时初始化总是返回 401 | 无 |
| `CAMPUS_MARKET_DB` | SQLite 数据文件 | `/data/campus-market.db` |
| `PORT` | 监听端口 | `8080` |

### 重新准备离线依赖

`maven-repo/` 由 `download-deps.sh` 生成：在能联网的电脑上，用与 Dockerfile 第一阶段相同的镜像执行同一条打包命令，
把用到的 Maven 插件和依赖下载到该目录。修改 `pom.xml` 中的依赖或插件后需要重新运行一次。

```bash
./download-deps.sh
```

`pom.xml` 中的测试依赖、Checkstyle、JaCoCo、SpotBugs 放在默认启用的 `dev` 配置中；镜像构建时加 `-Dserver`
关闭它，因此离线仓库只需包含编译和打包用到的插件（约 36 MB）。

## 接口

| 方法与路径 | 谁能调用 | 成功 | 对应的业务方法 |
| --- | --- | --- | --- |
| `GET /v1/ready` | 匿名 | 200 | `AuthService.isInitialized` |
| `POST /v1/bootstrap` | 持初始化令牌 | 201 | `AuthService.bootstrap` |
| `POST /v1/accounts` | 匿名，已初始化 | 201 | `AuthService.registerAccount` |
| `POST /v1/auth/login` | 匿名 | 200 | `AuthService.openSession` |
| `GET /v1/me` | 已登录 | 200 | `AuthService.authenticate` |
| `POST /v1/auth/logout` | 已登录 | 204 | `AuthService.logout` |
| `GET /v1/accounts` | 业务管理员 | 200 | `AuthService.listAccounts` |
| `PUT /v1/accounts/{id}/access` | 业务管理员 | 200 | `AuthService.updateAccess` |
| `POST /v1/item` | 业务管理员 | 201 | `ItemService.listByAdmin` |
| `GET /v1/item`、`GET /v1/item?id=` | 已登录 | 200 | `ItemService.listPresent`、`ItemService.get` |
| `PATCH /v1/item?id=` | 业务管理员 | 200 | `ItemService.changePrice` |
| `DELETE /v1/item?id=` | 业务管理员 | 204 | `ItemService.remove` |
| `POST /v1/reservations`（自选） | 买家 | 201 | `ReservationService.reserve` |

角色：注册默认角色 `buyer`（对应桌面端的普通用户），业务管理员 `admin`。一条 item 记录是一件商品，
`value` 是商品标价（分）；新增时服务端补齐卖家（当前管理员）、标题、分类、成色和描述，商品直接上架。

错误响应统一为 `{"code": "...", "message": "..."}`。受保护接口按“401 令牌 → 403 权限 → 400/415/422 参数 → 404/409”的顺序检查。

## 本机开发

需要 JDK 21：

```bash
./mvnw clean verify        # Windows 使用 mvnw.cmd：风格检查 + 编译 + 282 个测试 + 打包 + 覆盖率报告
java -cp target/campus-market-1.0.0.jar com.campusmarket.api.ApiServer   # HTTP 服务（需设置 CAMPUS_MARKET_DB）
java -jar target/campus-market-1.0.0.jar                                 # 桌面版
```

桌面版首次启动会在 `data/campus-market.db` 写入演示数据（管理员 `admin / Admin123`，普通用户 `251840001 / abc123`）。
HTTP 服务从空库启动，只建表，账号由 `POST /v1/bootstrap` 创建。

## 目录结构

```
code
├── Dockerfile                      两阶段构建：离线 Maven 打包 + JRE 运行
├── .dockerignore
├── download-deps.sh                联网下载离线依赖到 maven-repo/
├── maven-repo/                     离线 Maven 仓库（构建镜像用，不放进 git，随提交包附带）
├── pom.xml                         Maven 构建配置
├── mvnw / mvnw.cmd / .mvn          Maven Wrapper（本机开发用）
├── config/checkstyle/              Google 风格检查配置
└── src
    ├── main/java/com/campusmarket
    │   ├── api/                    实验五：HTTP 入口（路由、JSON、字段校验、各组接口）
    │   ├── App.java                桌面程序入口
    │   ├── AppContext.java         组装各层对象（两个入口共用）
    │   ├── model/ repository/ service/ exception/ util/   业务层，两个入口共用
    │   └── ui/                     Swing 界面
    ├── main/resources/schema.sql   数据库表结构
    └── test/java/...               单元、集成、端到端和模糊测试
```
