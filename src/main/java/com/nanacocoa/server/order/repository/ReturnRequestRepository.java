package com.nanacocoa.server.order.repository;
import com.nanacocoa.server.order.entity.ReturnRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ReturnRequestRepository extends JpaRepository<ReturnRequest, Long> {
    String WORK_STAGE = """
        case
            when r.status = REQUESTED then 'REVIEW'
            when r.type = RETURN and r.status in (APPROVED, COLLECTING) then 'COLLECTION'
            when r.status = RECEIVED or (r.type = CANCELLATION and r.status = APPROVED) then 'INSPECTION'
            else null
        end
        """;

    interface WorkCount {
        String getStage();
        long getTotal();
    }

    interface WorkItem {
        Long getId();
        String getOrderId();
        ReturnRequest.Type getType();
        ReturnRequest.Status getStatus();
        LocalDateTime getCreatedAt();
    }

    @Query("select " + WORK_STAGE + " as stage, count(r) as total from ReturnRequest r where ("
            + WORK_STAGE + ") is not null group by " + WORK_STAGE)
    List<WorkCount> countWorkByStage();

    @Query("""
        select r.id as id, r.order.orderId as orderId, r.type as type,
            r.status as status, r.createdAt as createdAt
        from ReturnRequest r where
        """ + WORK_STAGE + " = :stage order by r.createdAt asc, r.id asc")
    Slice<WorkItem> findWork(@Param("stage") String stage, Pageable pageable);

    @Query("select r.order.orderId from ReturnRequest r where r.id = :id")
    Optional<String> findOrderNumber(@Param("id") Long id);
    Optional<ReturnRequest> findByOrderIdAndRequestKey(Long orderId, String requestKey);
    Optional<ReturnRequest> findByActiveOrderId(Long orderId);
    List<ReturnRequest> findByOrderIdOrderByIdDesc(Long orderId);
    @Query("select r from ReturnRequest r where (:orderId is null or r.order.orderId = :orderId) and (:type is null or r.type = :type) and (:status is null or r.status = :status) order by r.createdAt desc, r.id desc")
    Slice<ReturnRequest> search(@Param("orderId") String orderId, @Param("type") ReturnRequest.Type type,
        @Param("status") ReturnRequest.Status status, Pageable pageable);
}
