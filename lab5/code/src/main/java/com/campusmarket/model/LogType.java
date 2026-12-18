package com.campusmarket.model;

/**
 * 操作日志类型，覆盖需求 REQ-012 列出的全部关键操作。
 */
public enum LogType {
  REGISTER("用户注册"),
  SAVE_DRAFT("保存草稿"),
  SUBMIT_REVIEW("提交审核"),
  REVIEW_PASS("审核通过"),
  REVIEW_REJECT("审核驳回"),
  UPDATE_ITEM("修改商品"),
  OFF_SHELF("卖家下架"),
  RESERVE("发起预约"),
  CONFIRM("确认预约"),
  REJECT("拒绝预约"),
  CANCEL("取消预约"),
  TERMINATE("终止交易"),
  COMPLETE("确认完成"),
  EXPIRE("超时释放"),
  REPORT("提交举报"),
  REPORT_DISMISS("驳回举报"),
  FORCE_OFF_SHELF("违规下架"),
  INIT_ADMIN("创建初始管理员"),
  CHANGE_ACCESS("调整账号权限"),
  ADMIN_LIST("管理员上架"),
  ADMIN_REMOVE("管理员删除商品");

  private final String label;

  LogType(String label) {
    this.label = label;
  }

  /** 返回中文名称。 */
  public String label() {
    return label;
  }

  @Override
  public String toString() {
    return label;
  }
}
