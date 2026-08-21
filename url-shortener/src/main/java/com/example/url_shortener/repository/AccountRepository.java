package com.example.url_shortener.repository;

import com.example.url_shortener.model.Account;
import org.springframework.data.cassandra.repository.CassandraRepository;

public interface AccountRepository extends CassandraRepository<Account, String> {
}
