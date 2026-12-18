package com.campusmarket.api;

import com.campusmarket.AppContext;
import com.sun.net.httpserver.HttpServer;
import java.io.File;
import java.io.IOException;
import java.io.PrintStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 实验五的 HTTP 服务入口。与桌面程序 {@link com.campusmarket.App} 共用同一套业务服务和数据库结构，
 * 只是把“读取界面输入、弹窗显示结果”换成了“读取 JSON 请求、返回 JSON 响应”。
 *
 * <p>运行配置全部来自环境变量：
 * <ul>
 *   <li>PORT：监听端口，默认 8080，总是绑定 0.0.0.0；</li>
 *   <li>CAMPUS_MARKET_DB：SQLite 数据文件，默认 /data/campus-market.db；</li>
 *   <li>COURSE_BOOTSTRAP_TOKEN：初始化令牌，只用于 POST /v1/bootstrap，不写入日志。</li>
 * </ul>
 */
public final class ApiServer implements AutoCloseable {

  /** 默认数据文件位置，Docker 镜像中 /data 挂载为数据卷。 */
  public static final String DEFAULT_DB = "/data/campus-market.db";

  private static final int WORKER_THREADS = 16;

  private final AppContext app;
  private final HttpServer server;
  private final ExecutorService workers;

  private ApiServer(AppContext app, HttpServer server, ExecutorService workers) {
    this.app = app;
    this.server = server;
    this.workers = workers;
  }

  /**
   * 打开数据库并开始监听。
   *
   * @param jdbcUrl 数据库地址
   * @param port 端口，0 表示随机端口（测试用）
   * @param bootstrapToken 初始化令牌，可以为 null
   * @param log 访问日志输出，可以为 null
   * @return 已启动的服务
   */
  public static ApiServer start(String jdbcUrl, int port, String bootstrapToken, PrintStream log)
      throws IOException {
    AppContext app = AppContext.open(jdbcUrl, Clock.systemDefaultZone());
    try {
      app.auth().warmUp();
      HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 128);
      ExecutorService workers = Executors.newFixedThreadPool(WORKER_THREADS, daemonThreads());
      server.setExecutor(workers);
      server.createContext("/", new ApiRouter(app, bootstrapToken, log));
      server.start();
      return new ApiServer(app, server, workers);
    } catch (IOException | RuntimeException e) {
      app.close();
      throw e;
    }
  }

  /** 实际监听的端口。 */
  public int port() {
    return server.getAddress().getPort();
  }

  @Override
  public void close() {
    server.stop(0);
    workers.shutdownNow();
    app.close();
  }

  /**
   * 启动 HTTP 服务。
   *
   * @param args 未使用
   */
  public static void main(String[] args) throws IOException {
    PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
    int port = Integer.parseInt(env("PORT", "8080"));
    File dbFile = new File(env("CAMPUS_MARKET_DB", DEFAULT_DB));
    File parent = dbFile.getAbsoluteFile().getParentFile();
    if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
      out.println("无法创建数据目录：" + parent);
      System.exit(1);
    }
    String token = System.getenv("COURSE_BOOTSTRAP_TOKEN");
    if (token == null || token.isBlank()) {
      out.println("警告：未设置 COURSE_BOOTSTRAP_TOKEN，POST /v1/bootstrap 将一直返回 401");
    }
    ApiServer server = start("jdbc:sqlite:" + dbFile.getPath(), port, token, out);
    Runtime.getRuntime().addShutdownHook(new Thread(server::close));
    out.printf("校园二手交易平台 HTTP 服务已启动：0.0.0.0:%d，数据文件 %s，初始化状态 %s%n",
        server.port(), dbFile.getPath(),
        server.app.auth().isInitialized() ? "已初始化" : "未初始化");
  }

  private static String env(String name, String fallback) {
    String value = System.getenv(name);
    return value == null || value.isBlank() ? fallback : value.trim();
  }

  private static ThreadFactory daemonThreads() {
    AtomicInteger count = new AtomicInteger();
    return runnable -> {
      Thread thread = new Thread(runnable, "api-worker-" + count.incrementAndGet());
      thread.setDaemon(true);
      return thread;
    };
  }
}
