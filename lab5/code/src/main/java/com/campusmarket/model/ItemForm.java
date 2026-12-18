package com.campusmarket.model;

import java.util.List;

/**
 * 卖家在“发布与编辑商品”页面填写的内容，价格保持用户输入的原始文本，由服务层统一校验。
 *
 * @param title 标题
 * @param category 分类
 * @param priceText 价格原始输入
 * @param quality 成色
 * @param description 描述
 * @param images 图片路径
 */
public record ItemForm(String title, Category category, String priceText, String quality,
    String description, List<String> images) {

  /** 构造时复制图片列表。 */
  public ItemForm {
    images = images == null ? List.of() : List.copyOf(images);
  }
}
