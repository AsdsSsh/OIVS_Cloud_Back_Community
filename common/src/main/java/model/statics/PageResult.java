package model.statics;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 分页结果包装类
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PageResult<T> {
    /** 当前页码（从 1 开始） */
    private Integer page;
    /** 每页大小 */
    private Integer size;
    /** 总记录数 */
    private Long total;
    /** 总页数 */
    private Integer totalPages;
    /** 当前页数据 */
    private List<T> records;

    public static <T> PageResult<T> of(List<T> records, Long total, Integer page, Integer size) {
        int totalPages = (int) Math.ceil((double) total / size);
        return new PageResult<>(page, size, total, totalPages, records);
    }
}
