package com.torquegestao.exception;

import org.springframework.http.HttpStatus;

public class TooManyRequestsException extends AppException {

    public static final String DEFAULT_MESSAGE = "Muitas tentativas. Tente novamente em instantes";
    public static final String LOCKED_MESSAGE =
            "Conta temporariamente bloqueada por excesso de tentativas. Tente novamente mais tarde";

    public TooManyRequestsException() {
        super(HttpStatus.TOO_MANY_REQUESTS, DEFAULT_MESSAGE);
    }

    public TooManyRequestsException(String message) {
        super(HttpStatus.TOO_MANY_REQUESTS, message);
    }
}
