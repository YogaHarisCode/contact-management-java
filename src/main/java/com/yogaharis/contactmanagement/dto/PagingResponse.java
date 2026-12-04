package com.yogaharis.contactmanagement.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Paging metadata returned next to a list of results (currently by {@code GET /api/contacts}).
 *
 * <p>It is serialized under the {@code paging} key of {@link WebResponse}.</p>
 *
 * @author Yoga Harisistianugroho
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class PagingResponse {

    /** Zero-based number of the returned page. */
    private Integer currentPage;

    /** Total number of pages for the query. {@code 0} when there is no result. */
    private Integer totalPage;

    /** Requested page size (maximum number of items per page). */
    private Integer size;
}