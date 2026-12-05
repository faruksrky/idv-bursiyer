package org.idv.bursiyer.repository;

import org.idv.bursiyer.domain.Member;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface MemberRepository extends JpaRepository<Member, Long> {

    List<Member> findAllByOrderByFullNameAsc();

    List<Member> findByActiveTrue();

    Optional<Member> findFirstByFullNameIgnoreCase(String fullName);
}
