package com.flm.dao;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.flm.model.Product;

import jakarta.transaction.Transactional;
import jakarta.persistence.LockModeType;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select p from Product p where p.productId = :id")
	Optional<Product> findLocked(@Param("id") long id);
	
	List<Product> findByProductNameContaining(String productName);

    boolean existsByProductNameIgnoreCase(String productName);

    boolean existsByProductNameIgnoreCaseAndProductIdNot(String productName, long productId);
	
	@Query("update Product p set p.stock=:stock where p.productId=:productId")
	@Modifying
	@Transactional
	int updateStock(@Param(value = "productId") long productId,@Param(value = "stock") int stock);
}
