package net.runelite.client.plugins.microbot.externalplugins;

import com.google.common.base.Strings;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Resolves plugin source trees and JAR files inside a local Microbot-Hub checkout.
 */
public final class MicrobotPluginHubPaths
{
	private static final String ASSET_EXTENSION = ".jar";

	private MicrobotPluginHubPaths()
	{
	}

	public static Optional<Path> resolveHubDirectory(String hubDirOverride)
	{
		if (!Strings.isNullOrEmpty(hubDirOverride))
		{
			Path configured = Path.of(hubDirOverride).toAbsolutePath().normalize();
			if (!Files.isDirectory(configured))
			{
				return Optional.empty();
			}
			return Optional.of(configured);
		}

		Path configured = MicrobotPluginHubConfig.localHubDirectory();
		return configured == null ? Optional.empty() : Optional.of(configured);
	}

	public static Optional<Path> resolvePluginSourceRoot(Path hubDir, String internalName)
	{
		if (hubDir == null || Strings.isNullOrEmpty(internalName))
		{
			return Optional.empty();
		}

		List<String> candidates = List.of(
			internalName + "/src/main/java",
			internalName + "/src",
			"plugins/" + internalName + "/src/main/java",
			"plugins/" + internalName + "/src",
			internalName
		);

		for (String candidate : candidates)
		{
			Path path = hubDir.resolve(candidate).normalize();
			if (containsJavaSource(path))
			{
				return Optional.of(path);
			}
		}

		return Optional.empty();
	}

	public static Optional<Path> resolveJarFile(Path hubDir, MicrobotPluginManifest manifest, String version)
	{
		if (hubDir == null || manifest == null || Strings.isNullOrEmpty(version))
		{
			return Optional.empty();
		}

		String artifactId = resolveArtifactId(manifest);
		String fileName = artifactId + "-" + version + ASSET_EXTENSION;

		if (!Strings.isNullOrEmpty(manifest.getDownloadUrl()))
		{
			Optional<Path> fromDownloadUrl = resolveRelativePath(hubDir, manifest.getDownloadUrl());
			if (fromDownloadUrl.isPresent())
			{
				return fromDownloadUrl;
			}
		}

		List<Path> candidates = new ArrayList<>();
		candidates.add(hubDir.resolve("jars").resolve(fileName));
		candidates.add(hubDir.resolve("releases").resolve(fileName));
		candidates.add(hubDir.resolve(fileName));
		if (!Strings.isNullOrEmpty(manifest.getInternalName()))
		{
			candidates.add(hubDir.resolve(manifest.getInternalName()).resolve(fileName));
			candidates.add(hubDir.resolve(manifest.getInternalName()).resolve("build").resolve("libs").resolve(fileName));
		}

		for (Path candidate : candidates)
		{
			if (Files.isRegularFile(candidate))
			{
				return Optional.of(candidate);
			}
		}

		return findJarByPrefix(hubDir, artifactId);
	}

	private static Optional<Path> findJarByPrefix(Path hubDir, String artifactId)
	{
		String prefix = artifactId.toLowerCase(Locale.ROOT) + "-";
		try (Stream<Path> walk = Files.walk(hubDir, 4))
		{
			return walk
				.filter(Files::isRegularFile)
				.filter(path -> {
					String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
					return name.startsWith(prefix) && name.endsWith(ASSET_EXTENSION);
				})
				.findFirst();
		}
		catch (IOException e)
		{
			return Optional.empty();
		}
	}

	public static Optional<Path> resolveRelativePath(Path hubDir, String downloadUrl)
	{
		if (downloadUrl.startsWith("http://") || downloadUrl.startsWith("https://") || downloadUrl.startsWith("file:"))
		{
			return Optional.empty();
		}

		Path candidate = hubDir.resolve(downloadUrl).normalize();
		if (candidate.startsWith(hubDir) && Files.isRegularFile(candidate))
		{
			return Optional.of(candidate);
		}
		return Optional.empty();
	}

	private static boolean containsJavaSource(Path directory)
	{
		if (!Files.isDirectory(directory))
		{
			return false;
		}

		try
		{
			final boolean[] found = {false};
			Files.walkFileTree(directory, new SimpleFileVisitor<>()
			{
				@Override
				public FileVisitResult visitFile(Path file, BasicFileAttributes attrs)
				{
					if (file.toString().endsWith(".java"))
					{
						found[0] = true;
						return FileVisitResult.TERMINATE;
					}
					return FileVisitResult.CONTINUE;
				}

				@Override
				public FileVisitResult visitFileFailed(Path file, IOException exc)
				{
					return FileVisitResult.CONTINUE;
				}
			});
			return found[0];
		}
		catch (IOException e)
		{
			return false;
		}
	}

	private static String resolveArtifactId(MicrobotPluginManifest manifest)
	{
		if (!Strings.isNullOrEmpty(manifest.getArtifactId()))
		{
			return manifest.getArtifactId();
		}
		return manifest.getInternalName();
	}
}
