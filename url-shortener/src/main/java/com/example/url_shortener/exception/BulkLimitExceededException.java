package com.example.url_shortener.exception;

public class BulkLimitExceededException extends RuntimeException {

    public BulkLimitExceededException(int requestedItemCount, int maximumAllowedItems) {
        super("Bulk request contains " + requestedItemCount
                + " items; the maximum allowed is " + maximumAllowedItems);
    }
}
