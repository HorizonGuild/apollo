package com.ctrip.framework.apollo.portal.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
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
  public ResponseEntity<Void> handleStatus(ResponseStatusException exception,
      HttpServletRequest request, HttpServletResponse response) throws IOException {
    if (exception.getStatusCode().value() == HttpServletResponse.SC_FORBIDDEN
        && acceptsHtml(request.getHeader(HttpHeaders.ACCEPT))) {
      response.sendError(HttpServletResponse.SC_FORBIDDEN);
      return null;
    }
    return ResponseEntity.status(exception.getStatusCode()).build();
  }

  private boolean acceptsHtml(String accept) {
    try {
      return MediaType.parseMediaTypes(accept).stream().anyMatch(type ->
          MediaType.TEXT_HTML.equalsTypeAndSubtype(type) && type.getQualityValue() > 0);
    } catch (InvalidMediaTypeException ignored) {
      return false;
    }
  }
}
