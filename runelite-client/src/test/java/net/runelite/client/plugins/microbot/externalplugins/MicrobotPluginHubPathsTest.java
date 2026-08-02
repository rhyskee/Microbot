package net.runelite.client.plugins.microbot.externalplugins;

import org.junit.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MicrobotPluginHubPathsTest
{
	@Test
	public void resolvePluginSourceRootFindsGradleLayout() throws IOException
	{
		Path hubDir = Files.createTempDirectory("microbot-hub-test");
		Path sourceRoot = hubDir.resolve("example-plugin/src/main/java/com/example");
		Files.createDirectories(sourceRoot);
		Files.writeString(sourceRoot.resolve("ExamplePlugin.java"), "package com.example; class ExamplePlugin {}");

		Optional<Path> resolved = MicrobotPluginHubPaths.resolvePluginSourceRoot(hubDir, "example-plugin");

		assertTrue(resolved.isPresent());
		assertEquals(hubDir.resolve("example-plugin/src/main/java").normalize(), resolved.get().normalize());
	}

	@Test
	public void resolveJarFileFindsJarsDirectory() throws IOException
	{
		Path hubDir = Files.createTempDirectory("microbot-hub-jars");
		Files.createDirectories(hubDir.resolve("jars"));
		Path jar = hubDir.resolve("jars/example-plugin-1.0.0.jar");
		Files.writeString(jar, "fake-jar");

		MicrobotPluginManifest manifest = new MicrobotPluginManifest();
		manifest.setInternalName("example-plugin");
		manifest.setArtifactId("example-plugin");
		manifest.setVersion("1.0.0");

		Optional<Path> resolved = MicrobotPluginHubPaths.resolveJarFile(hubDir, manifest, "1.0.0");

		assertTrue(resolved.isPresent());
		assertEquals(jar.normalize(), resolved.get().normalize());
	}

	@Test
	public void resolveRelativePathRejectsTraversal() throws IOException
	{
		Path hubDir = Files.createTempDirectory("microbot-hub-relative");
		Optional<Path> resolved = MicrobotPluginHubPaths.resolveRelativePath(hubDir, "../outside.jar");
		assertFalse(resolved.isPresent());
	}
}
