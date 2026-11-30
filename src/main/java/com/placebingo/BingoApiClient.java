package com.placebingo;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.util.function.Consumer;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Talks to the bingo Google Sheet (Apps Script web app) and to Discord webhooks. */
@Slf4j
@Singleton
class BingoApiClient
{
	private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");
	private static final MediaType PNG = MediaType.parse("image/png");

	@Inject
	private OkHttpClient http;

	@Inject
	private Gson gson;

	/** GET the board, items and standings for this player. */
	void fetchState(String scriptUrl, String key, String player,
		Consumer<BingoModels.BingoState> onSuccess, Consumer<String> onError)
	{
		HttpUrl base = HttpUrl.parse(scriptUrl.trim());
		if (base == null)
		{
			onError.accept("The bingo sheet URL in the plugin settings isn't a valid link.");
			return;
		}
		HttpUrl url = base.newBuilder()
			.addQueryParameter("key", key.trim())
			.addQueryParameter("player", player)
			.build();

		http.newCall(new Request.Builder().url(url).get().build()).enqueue(
			jsonCallback(BingoModels.BingoState.class, onSuccess, onError));
	}

	/** POST one drop to the sheet. Apps Script answers with a redirect, which OkHttp follows. */
	void submitDrop(String scriptUrl, BingoModels.DropSubmission drop,
		Consumer<BingoModels.DropResult> onSuccess, Consumer<String> onError)
	{
		HttpUrl url = HttpUrl.parse(scriptUrl.trim());
		if (url == null)
		{
			onError.accept("The bingo sheet URL in the plugin settings isn't a valid link.");
			return;
		}
		Request req = new Request.Builder()
			.url(url)
			.post(RequestBody.create(JSON, gson.toJson(drop)))
			.build();
		http.newCall(req).enqueue(jsonCallback(BingoModels.DropResult.class, onSuccess, onError));
	}

	/** Post a message, optionally with a PNG screenshot, to a Discord webhook. */
	void postToDiscord(String webhookUrl, String content, byte[] png)
	{
		HttpUrl url = HttpUrl.parse(webhookUrl.trim());
		if (url == null)
		{
			log.warn("Invalid Discord webhook URL");
			return;
		}

		JsonObject payload = new JsonObject();
		payload.addProperty("content", content);
		JsonObject mentions = new JsonObject();
		mentions.add("parse", new com.google.gson.JsonArray()); // never ping anyone
		payload.add("allowed_mentions", mentions);

		MultipartBody.Builder body = new MultipartBody.Builder()
			.setType(MultipartBody.FORM)
			.addFormDataPart("payload_json", gson.toJson(payload));
		if (png != null)
		{
			body.addFormDataPart("file", "bingo-drop.png", RequestBody.create(PNG, png));
		}

		http.newCall(new Request.Builder().url(url).post(body.build()).build()).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				log.warn("Discord post failed", e);
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				if (!response.isSuccessful())
				{
					log.warn("Discord post returned {}", response.code());
				}
				response.close();
			}
		});
	}

	private <T> Callback jsonCallback(Class<T> type, Consumer<T> onSuccess, Consumer<String> onError)
	{
		return new Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				log.warn("Bingo sheet request failed", e);
				onError.accept("Couldn't reach the bingo sheet.");
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				try (ResponseBody body = response.body())
				{
					if (!response.isSuccessful() || body == null)
					{
						onError.accept("The bingo sheet returned an error (" + response.code() + ").");
						return;
					}
					String text = body.string();
					try
					{
						T parsed = gson.fromJson(text, type);
						if (parsed == null)
						{
							onError.accept("The bingo sheet sent an empty reply.");
							return;
						}
						onSuccess.accept(parsed);
					}
					catch (JsonParseException e)
					{
						// Usually a Google sign-in page: the web app isn't shared with "Anyone"
						log.warn("Unexpected reply from bingo sheet: {}", text.length() > 200 ? text.substring(0, 200) : text);
						onError.accept("The bingo sheet didn't reply as expected. Check the web app is deployed with access set to Anyone.");
					}
				}
				catch (IOException e)
				{
					onError.accept("Couldn't read the bingo sheet's reply.");
				}
			}
		};
	}
}
