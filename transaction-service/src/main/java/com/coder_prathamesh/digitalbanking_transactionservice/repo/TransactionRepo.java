package com.coder_prathamesh.digitalbanking_transactionservice.repo;

import com.coder_prathamesh.digitalbanking_transactionservice.dto.TransactionResponse;
import com.coder_prathamesh.digitalbanking_transactionservice.entity.Transaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TransactionRepo extends JpaRepository<Transaction, String> {

    List<Transaction> findBySenderAccountNumberOrderByCreatedAtDesc(String accountNumber);
}
