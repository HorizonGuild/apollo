/*
 * Copyright 2025 Apollo Authors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */
package com.ctrip.framework.apollo.biz.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.ctrip.framework.apollo.biz.AbstractIntegrationTest;
import com.ctrip.framework.apollo.biz.entity.ReleaseHistory;
import com.ctrip.framework.apollo.biz.service.ReleaseHistoryService;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import org.junit.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.Sql.ExecutionPhase;

/**
 * @author kl (http://kailing.pub)
 * @since 2023/3/23
 */
public class ReleaseHistoryRepositoryTest extends AbstractIntegrationTest {

  @Autowired
  private ReleaseHistoryRepository releaseHistoryRepository;

  @Autowired
  private ReleaseHistoryService releaseHistoryService;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @Test
  @Sql(scripts = "/sql/release-history-test.sql", executionPhase = ExecutionPhase.BEFORE_TEST_METHOD)
  @Sql(scripts = "/sql/clean.sql", executionPhase = ExecutionPhase.AFTER_TEST_METHOD)
  public void testFindReleaseHistoryByInclusiveDatesAcrossPages() {
    Instant start = Instant.parse("2026-12-15T00:00:00Z");
    Instant end = start.plusSeconds(60);
    jdbcTemplate.update("UPDATE ReleaseHistory SET DataChange_LastTime = ? WHERE Id >= 4",
        Timestamp.from(start.minusSeconds(1)));
    jdbcTemplate.update("UPDATE ReleaseHistory SET DataChange_LastTime = ? WHERE Id = 1",
        Timestamp.from(end));
    jdbcTemplate.update("UPDATE ReleaseHistory SET DataChange_LastTime = ? WHERE Id in (2, 3)",
        Timestamp.from(start));
    List<Long> first = releaseHistoryService.findReleaseHistoriesByNamespace(APP_ID, CLUSTER_NAME,
        NAMESPACE_NAME, Date.from(start), Date.from(end), PageRequest.of(0, 2))
        .map(ReleaseHistory::getId).getContent();
    assertEquals(List.of(1L, 3L), first);

    List<Long> next = releaseHistoryService.findReleaseHistoriesByNamespace(APP_ID, CLUSTER_NAME,
        NAMESPACE_NAME, Date.from(start), Date.from(end), PageRequest.of(1, 2))
        .map(ReleaseHistory::getId).getContent();
    assertEquals(List.of(2L), next);
  }

  @Test
  @Sql(scripts = "/sql/release-history-test.sql",
      executionPhase = ExecutionPhase.BEFORE_TEST_METHOD)
  @Sql(scripts = "/sql/clean.sql", executionPhase = ExecutionPhase.AFTER_TEST_METHOD)
  public void testFindReleaseHistoryRetentionMaxId() {
    Page<ReleaseHistory> releaseHistoryPage = releaseHistoryRepository
        .findByAppIdAndClusterNameAndNamespaceNameAndBranchNameOrderByIdDesc(APP_ID, CLUSTER_NAME,
            NAMESPACE_NAME, BRANCH_NAME, PageRequest.of(1, 1));
    assertEquals(5, releaseHistoryPage.getContent().get(0).getId());

    releaseHistoryPage = releaseHistoryRepository
        .findByAppIdAndClusterNameAndNamespaceNameAndBranchNameOrderByIdDesc(APP_ID, CLUSTER_NAME,
            NAMESPACE_NAME, BRANCH_NAME, PageRequest.of(2, 1));
    assertEquals(4, releaseHistoryPage.getContent().get(0).getId());

    releaseHistoryPage = releaseHistoryRepository
        .findByAppIdAndClusterNameAndNamespaceNameAndBranchNameOrderByIdDesc(APP_ID, CLUSTER_NAME,
            NAMESPACE_NAME, BRANCH_NAME, PageRequest.of(5, 1));
    assertEquals(1, releaseHistoryPage.getContent().get(0).getId());

    releaseHistoryRepository.deleteAll();
    releaseHistoryPage = releaseHistoryRepository
        .findByAppIdAndClusterNameAndNamespaceNameAndBranchNameOrderByIdDesc(APP_ID, CLUSTER_NAME,
            NAMESPACE_NAME, BRANCH_NAME, PageRequest.of(1, 1));
    assertTrue(releaseHistoryPage.isEmpty());
  }

  @Test
  @Sql(scripts = "/sql/release-history-test.sql",
      executionPhase = ExecutionPhase.BEFORE_TEST_METHOD)
  @Sql(scripts = "/sql/clean.sql", executionPhase = ExecutionPhase.AFTER_TEST_METHOD)
  public void testFindFirst100ByAppIdAndClusterNameAndNamespaceNameAndBranchNameAndIdLessThanEqualOrderByIdAsc() {

    int releaseHistoryRetentionSize = 2;
    Page<ReleaseHistory> releaseHistoryPage = releaseHistoryRepository
        .findByAppIdAndClusterNameAndNamespaceNameAndBranchNameOrderByIdDesc(APP_ID, CLUSTER_NAME,
            NAMESPACE_NAME, BRANCH_NAME, PageRequest.of(releaseHistoryRetentionSize, 1));
    long releaseMaxId = releaseHistoryPage.getContent().get(0).getId();
    List<ReleaseHistory> releaseHistories = releaseHistoryRepository
        .findFirst100ByAppIdAndClusterNameAndNamespaceNameAndBranchNameAndIdLessThanEqualOrderByIdAsc(
            APP_ID, CLUSTER_NAME, NAMESPACE_NAME, BRANCH_NAME, releaseMaxId);
    assertEquals(4, releaseHistories.size());

    releaseHistoryRetentionSize = 1;
    releaseHistoryPage = releaseHistoryRepository
        .findByAppIdAndClusterNameAndNamespaceNameAndBranchNameOrderByIdDesc(APP_ID, CLUSTER_NAME,
            NAMESPACE_NAME, BRANCH_NAME, PageRequest.of(releaseHistoryRetentionSize, 1));
    releaseMaxId = releaseHistoryPage.getContent().get(0).getId();
    releaseHistories = releaseHistoryRepository
        .findFirst100ByAppIdAndClusterNameAndNamespaceNameAndBranchNameAndIdLessThanEqualOrderByIdAsc(
            APP_ID, CLUSTER_NAME, NAMESPACE_NAME, BRANCH_NAME, releaseMaxId);
    assertEquals(5, releaseHistories.size());
  }
}
