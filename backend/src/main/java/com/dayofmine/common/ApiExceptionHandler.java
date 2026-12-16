package com.dayofmine.common;

import com.dayofmine.auth.RateLimitExceededException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice
public class ApiExceptionHandler {
  public record ErrorBody(String code,String message,List<?> details,Instant timestamp,String path,String requestId) {}
  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<ErrorBody> validation(MethodArgumentNotValidException e,HttpServletRequest r){
    var d=e.getBindingResult().getFieldErrors().stream().map(x->x.getField()+": "+x.getDefaultMessage()).toList();
    return body(HttpStatus.BAD_REQUEST,"VALIDATION_ERROR","请求参数校验失败",d,r);
  }
  @ExceptionHandler(ConstraintViolationException.class) ResponseEntity<ErrorBody> constraint(Exception e,HttpServletRequest r){ return body(HttpStatus.BAD_REQUEST,"VALIDATION_ERROR",e.getMessage(),List.of(),r); }
  @ExceptionHandler(NoSuchElementException.class) ResponseEntity<ErrorBody> missing(Exception e,HttpServletRequest r){ return body(HttpStatus.NOT_FOUND,"NOT_FOUND",e.getMessage(),List.of(),r); }
  @ExceptionHandler(AccessDeniedException.class) ResponseEntity<ErrorBody> denied(Exception e,HttpServletRequest r){ return body(HttpStatus.FORBIDDEN,"FORBIDDEN","无权访问该资源",List.of(),r); }
  @ExceptionHandler(BadCredentialsException.class) ResponseEntity<ErrorBody> credentials(Exception e,HttpServletRequest r){ return body(HttpStatus.UNAUTHORIZED,"AUTH_FAILED",e.getMessage(),List.of(),r); }
  @ExceptionHandler(RateLimitExceededException.class)
  ResponseEntity<ErrorBody> rateLimited(RateLimitExceededException e, HttpServletRequest r) {
    return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
        .header(HttpHeaders.RETRY_AFTER, String.valueOf(e.retryAfterSeconds()))
        .body(new ErrorBody("RATE_LIMITED", e.getMessage(), List.of(), Instant.now(), r.getRequestURI(), r.getHeader("X-Request-ID")));
  }
  @ExceptionHandler(IllegalArgumentException.class) ResponseEntity<ErrorBody> illegal(Exception e,HttpServletRequest r){ return body(HttpStatus.BAD_REQUEST,"BAD_REQUEST",e.getMessage(),List.of(),r); }
  @ExceptionHandler(IllegalStateException.class) ResponseEntity<ErrorBody> unavailable(Exception e,HttpServletRequest r){ return body(HttpStatus.SERVICE_UNAVAILABLE,"SERVICE_UNAVAILABLE",e.getMessage(),List.of(),r); }
  @ExceptionHandler(DataIntegrityViolationException.class) ResponseEntity<ErrorBody> conflict(Exception e,HttpServletRequest r){ return body(HttpStatus.CONFLICT,"CONFLICT","数据已存在，请更换后重试",List.of(),r); }
  private ResponseEntity<ErrorBody> body(HttpStatus s,String c,String m,List<?> d,HttpServletRequest r){ return ResponseEntity.status(s).body(new ErrorBody(c,m,d,Instant.now(),r.getRequestURI(),r.getHeader("X-Request-ID"))); }
}
