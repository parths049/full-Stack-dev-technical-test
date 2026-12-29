package com.example.inventory.exception;

/** An edit cannot be saved because of another entry or another edit. The message is written for the person editing. */
public class ProductConflictException extends RuntimeException {

	public ProductConflictException(String message) {
		super(message);
	}

}
