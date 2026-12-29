package com.example.inventory.exception;

/** The file as a whole cannot be imported. The message is written for the person who uploaded it. */
public class InvalidWorkbookException extends RuntimeException {

	public InvalidWorkbookException(String message) {
		super(message);
	}

	public InvalidWorkbookException(String message, Throwable cause) {
		super(message, cause);
	}

}
