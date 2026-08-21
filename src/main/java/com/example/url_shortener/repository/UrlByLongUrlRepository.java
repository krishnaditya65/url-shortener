package com.example.url_shortener.repository;

import com.example.url_shortener.model.UrlByLongUrl;
import org.springframework.data.cassandra.repository.CassandraRepository;

public interface UrlByLongUrlRepository extends CassandraRepository<UrlByLongUrl, String> {
}
