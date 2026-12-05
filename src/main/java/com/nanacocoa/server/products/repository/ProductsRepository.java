package com.nanacocoa.server.products.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import com.nanacocoa.server.products.entity.Products;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProductsRepository extends JpaRepository<Products, Long> {
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select p from Products p where p.id = :id")
	Optional<Products> findByIdForUpdate(@Param("id") Long id);

    String NAME_FILTER = "(:term = '' or locate(:term, lower(p.name)) > 0)";
    String SEARCH_FILTER = " where (:category is null or p.categoryId = :category) and " + NAME_FILTER;

    @Query("select p from Products p where " + NAME_FILTER + """
        and (:availability is null or :availability = case
            when p.saleStatus = com.nanacocoa.server.products.entity.SaleStatus.STOPPED then 'STOPPED'
            when p.stockQuantity = 0 then 'SOLD_OUT'
            else 'ON_SALE' end)
        order by p.createdAt desc, p.id desc
        """)
    Page<Products> searchInventory(@Param("term") String term, @Param("availability") String availability, Pageable page);

    @Query("select p from Products p where " + NAME_FILTER + """
        and p.saleStatus = com.nanacocoa.server.products.entity.SaleStatus.STOPPED and p.stockQuantity > 0
        order by p.createdAt desc, p.id desc
        """)
    Page<Products> findActivationCandidates(@Param("term") String term, Pageable page);

    @Query("select count(p) from Products p" + SEARCH_FILTER)
    long countSearch(@Param("term") String term, @Param("category") Long category);

    @Query("select p from Products p" + SEARCH_FILTER + " order by p.createdAt desc, p.id desc")
    List<Products> search(@Param("term") String term, @Param("category") Long category,
            Pageable page);

    @Query("select p from Products p" + SEARCH_FILTER + " order by p.price asc, p.createdAt desc, p.id desc")
    List<Products> searchByPriceAsc(@Param("term") String term, @Param("category") Long category,
            Pageable page);

    @Query("select p from Products p" + SEARCH_FILTER + " order by p.price desc, p.createdAt desc, p.id desc")
    List<Products> searchByPriceDesc(@Param("term") String term, @Param("category") Long category,
            Pageable page);

	boolean existsByName(String name);

	List<Products> findAllByOrderByCreatedAtDescIdDesc();
}
