package com.shk.mybudget.exception;

/**
 * The requested resource does not exist or does not belong to the current user. Maps to 404.
 */
public class ResourceNotFoundException extends RuntimeException {

	public ResourceNotFoundException(String resource, Object id) {
		super(resource + " with id " + id + " was not found");
	}
}
