package com.ctrip.framework.apollo.portal.controller;

import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

/** Preserves explicit HTTP status codes before Apollo's generic error handler runs. */
@Profile("auth")
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class HubStatusAdvice {
  @ExceptionHandler(ResponseStatusException.class)
  public ResponseEntity<Void> handleStatus(ResponseStatusException exception) {
    return ResponseEntity.status(exception.getStatusCode()).build();
  }
}
