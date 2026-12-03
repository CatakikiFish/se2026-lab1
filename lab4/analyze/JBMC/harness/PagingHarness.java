import com.campusmarket.model.ItemQuery;
import com.campusmarket.model.PageResult;
import java.util.List;

/**
 * JBMC 验证入口：模拟 ItemRepository.search 的分页过程。
 * page、size、total 由 JBMC 取任意值，检查 totalPages 不会除以 0 且结果至少为 1。
 */
public class PagingHarness {

  public static void check(int page, int size, long total) {
    if (total < 0) {
      return; // COUNT(*) 的结果不会是负数
    }
    ItemQuery query = new ItemQuery(null, null, null, null, null, null, page, size);
    PageResult<Object> result = new PageResult<>(List.of(), total, query.page(), query.size());
    int pages = result.totalPages();
    assert pages >= 1 : "总页数至少为 1";
  }
}
