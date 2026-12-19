/*
 * NOTICE OF MODIFICATION:
 * This file has been modified from the original Spark source (https://github.com/perwendel/spark)
 * by the roast-java fork in 2026: move from the package "spark" to "io.github.instreest.roast".
 * The original copyright and license notices are retained.
 */
package io.github.instreest.roast.examples.transformer;

import io.github.instreest.roast.ResponseTransformer;

import com.google.gson.Gson;

public class JsonTransformer implements ResponseTransformer {

	private Gson gson = new Gson();

	@Override
	public String render(Object model) {
		return gson.toJson(model);
	}

}
