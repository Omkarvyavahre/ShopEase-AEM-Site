package com.nbc.ubd.caf.core.oauth.impl;

import org.scribe.exceptions.OAuthException;
import org.scribe.extractors.AccessTokenExtractor;
import org.scribe.model.Token;
import org.scribe.utils.OAuthEncoder;
import org.scribe.utils.Preconditions;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class AzureOAuth2IdTokenExtractorImpl implements AccessTokenExtractor {

	private static final String TOKEN_REGEX = "id_token\":\"([^\"]+)";
	private static final String EMPTY_SECRET = "";

	/**
	 * {@inheritDoc}
	 */
	public Token extract(String response) {

		Preconditions.checkEmptyString(response,
				"Response body is incorrect. Can't extract a token from an empty string");

		Matcher matcher = Pattern.compile(TOKEN_REGEX).matcher(response);
		if (matcher.find()) {
			String strToken = OAuthEncoder.decode(matcher.group(1));

			Token token = new Token(strToken, EMPTY_SECRET, response);
			return token;
		} else {
			throw new OAuthException("Response body is incorrect. Can't extract a token from this: '" + response + "'",
					null);
		}
	}

}

