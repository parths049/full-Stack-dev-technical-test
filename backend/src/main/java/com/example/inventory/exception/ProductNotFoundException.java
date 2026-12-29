package com.example.inventory.exception;

public class ProductNotFoundException extends RuntimeException {

	public ProductNotFoundException() {
		super("This entry no longer exists. Someone may have deleted it.");
	}

}
