package org.idv.bursiyer.repository;

import org.idv.bursiyer.domain.MemberTransaction;
import org.idv.bursiyer.domain.MemberTransactionType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface MemberTransactionRepository extends JpaRepository<MemberTransaction, Long> {

    @Query("""
            SELECT t FROM MemberTransaction t
            WHERE t.member.id = :memberId
            ORDER BY t.transactionDate ASC, t.id ASC
            """)
    List<MemberTransaction> findLedger(@Param("memberId") Long memberId);

    @Query("""
            SELECT t FROM MemberTransaction t
            JOIN FETCH t.member
            """)
    List<MemberTransaction> findAllWithMember();

    @Query("""
            SELECT t.periodYear * 100 + t.periodMonth FROM MemberTransaction t
            WHERE t.member.id = :memberId AND t.type = :type
            """)
    List<Integer> findAccruedPeriods(@Param("memberId") Long memberId, @Param("type") MemberTransactionType type);
}
