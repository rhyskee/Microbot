package net.runelite.client.plugins.microbot.externalplugins;

import com.google.common.base.Strings;
import lombok.extern.slf4j.Slf4j;
import okhttp3.HttpUrl;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Resolves Microbot Plugin Hub endpoints for production and local development.
 * <p>
 * Local development can point at a Microbot-Hub checkout via
 * {@code -Dmicrobot.pluginhub.dir=/path/to/Microbot-Hub} or the
 * {@code MICROBOT_PLUGINHUB_DIR} environment variable. An HTTP mirror is also
 * supported via {@code -Dmicrobot.pluginhub.url=http://127.0.0.1:8080/}.
 */
@Slf4j
public final class MicrobotPluginHubConfig
{
	public static final String PROP_HUB_URL = "microbot.pluginhub.url";
	public static final String PROP_HUB_DIR = "microbot.pluginhub.dir";
	public static final String PROP_RELEASES_URL = "microbot.pluginhub.releases.url";
	public static final String ENV_HUB_DIR = "MICROBOT_PLUGINHUB_DIR";
	public static final String ENV_HUB_URL = "MICROBOT_PLUGINHUB_URL";

	private static final HttpUrl DEFAULT_HUB_URL = HttpUrl.parse("https://chsami.github.io/Microbot-Hub/");
	private static final HttpUrl DEFAULT_RELEASES_URL = HttpUrl.parse(
		"https://github.com/chsami/Microbot-Hub/releases/download/latest-release/"
	);
	private static final HttpUrl DEFAULT_RELEASES_API_URL = HttpUrl.parse(
		"https://api.github.com/repos/chsami/Microbot-Hub/releases"
	);

	private static volatile boolean logged;

	private MicrobotPluginHubConfig()
	{
	}

	public static Path localHubDirectory()
	{
		String configured = firstNonEmpty(
			System.getProperty(PROP_HUB_DIR),
			System.getenv(ENV_HUB_DIR)
		);
		if (Strings.isNullOrEmpty(configured))
		{
			return null;
		}

		Path dir = Paths.get(configured).toAbsolutePath().normalize();
		if (!Files.isDirectory(dir))
		{
			log.warn("Configured Microbot hub directory does not exist: {}", dir);
			return null;
		}

		logLocalModeOnce(dir);
		return dir;
	}

	public static HttpUrl hubBaseUrl()
	{
		Path localDir = localHubDirectory();
		if (localDir != null)
		{
			return null;
		}

		String configured = firstNonEmpty(
			System.getProperty(PROP_HUB_URL),
			System.getenv(ENV_HUB_URL)
		);
		if (!Strings.isNullOrEmpty(configured))
		{
			HttpUrl url = HttpUrl.parse(configured);
			if (url == null)
			{
				log.warn("Invalid {} value: {}", PROP_HUB_URL, configured);
				return DEFAULT_HUB_URL;
			}
			logLocalModeOnce(url);
			return url;
		}

		return DEFAULT_HUB_URL;
	}

	public static HttpUrl releasesBaseUrl()
	{
		if (localHubDirectory() != null)
		{
			return null;
		}

		String configured = System.getProperty(PROP_RELEASES_URL);
		if (!Strings.isNullOrEmpty(configured))
		{
			HttpUrl url = HttpUrl.parse(configured);
			if (url == null)
			{
				log.warn("Invalid {} value: {}", PROP_RELEASES_URL, configured);
				return DEFAULT_RELEASES_URL;
			}
			return url;
		}

		return DEFAULT_RELEASES_URL;
	}

	public static HttpUrl releasesApiUrl()
	{
		if (localHubDirectory() != null)
		{
			return null;
		}
		return DEFAULT_RELEASES_API_URL;
	}

	public static boolean isLocalDirectoryMode()
	{
		return localHubDirectory() != null;
	}

	public static boolean isLocalDevelopmentMode()
	{
		return isLocalDirectoryMode() || !DEFAULT_HUB_URL.equals(hubBaseUrl());
	}

	public static boolean isAllowedJarUrl(HttpUrl url)
	{
		if (url == null)
		{
			return false;
		}

		if (url.isHttps())
		{
			return true;
		}

		if (!"http".equalsIgnoreCase(url.scheme()))
		{
			return false;
		}

		String host = url.host();
		return "127.0.0.1".equals(host)
			|| "localhost".equalsIgnoreCase(host)
			|| "[::1]".equals(host)
			|| "0:0:0:0:0:0:0:1".equalsIgnoreCase(host);
	}

	private static void logLocalModeOnce(Object target)
	{
		if (logged)
		{
			return;
		}
		logged = true;
		log.info("Microbot Plugin Hub using local development target: {}", target);
	}

	private static String firstNonEmpty(String... values)
	{
		for (String value : values)
		{
			if (!Strings.isNullOrEmpty(value))
			{
				return value;
			}
		}
		return null;
	}
}
