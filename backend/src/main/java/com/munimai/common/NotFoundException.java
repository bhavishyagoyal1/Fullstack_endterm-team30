package com.munimai.common;

import java.util.Map;
import org.springframework.http.HttpStatus;

public class NotFoundException extends ApiException {

    public NotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, "NOT_FOUND", message);
    }

    public NotFoundException(String resource, Object id) {
        this(resource + " not found: " + id);
    }

    public NotFoundException(String message, Map<String, Object> details) {
        super(HttpStatus.NOT_FOUND, "NOT_FOUND", message, details);
    }
}
