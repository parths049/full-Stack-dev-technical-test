package com.example.inventory.exception;

/** An edit has a value that is not allowed. The message is written for the person editing. */
public class InvalidProductException extends RuntimeException {

	public InvalidProductException(String message) {
		super(message);
	}

}
