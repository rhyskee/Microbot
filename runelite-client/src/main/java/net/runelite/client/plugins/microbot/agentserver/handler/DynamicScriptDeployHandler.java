package net.runelite.client.plugins.microbot.agentserver.handler;

import com.google.gson.Gson;
import com.sun.net.httpserver.HttpExchange;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.microbot.agentserver.scripting.DeployedScript;
import net.runelite.client.plugins.microbot.agentserver.scripting.DynamicScriptManager;
import net.runelite.client.plugins.microbot.externalplugins.MicrobotPluginHubConfig;
import net.runelite.client.plugins.microbot.externalplugins.MicrobotPluginHubPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * HTTP handler for runtime script deployment.
 * <p>
 * Endpoints:
 * <ul>
 *   <li>{@code GET  /scripts/deploy}              — list all deployments</li>
 *   <li>{@code POST /scripts/deploy}              — deploy (compile + load + start)</li>
 *   <li>{@code POST /scripts/deploy/reload}       — reload an existing deployment</li>
 *   <li>{@code POST /scripts/deploy/undeploy}     — stop and remove a deployment</li>
 *   <li>{@code POST /scripts/deploy/hub}          — deploy a plugin from a local Microbot-Hub checkout</li>
 *   <li>{@code POST /scripts/deploy/hub/reload}   — reload a hub deployment</li>
 * </ul>
 */
@Slf4j
public class DynamicScriptDeployHandler extends AgentHandler {

    private static final String BASE_PATH = "/scripts/deploy";
    private final DynamicScriptManager manager = DynamicScriptManager.getInstance();

    public DynamicScriptDeployHandler(Gson gson) {
        super(gson);
    }

    @Override
    public String getPath() {
        return BASE_PATH;
    }

    @Override
    protected void handleRequest(HttpExchange exchange) throws IOException {
        String sub = getSubPath(exchange, BASE_PATH);
        String method = exchange.getRequestMethod().toUpperCase();

        switch (sub) {
            case "":
            case "/":
                if ("GET".equals(method)) {
                    handleList(exchange);
                } else if ("POST".equals(method)) {
                    handleDeploy(exchange);
                } else {
                    sendJson(exchange, 405, errorResponse("Use GET to list or POST to deploy."));
                }
                break;
            case "/reload":
                handleReload(exchange);
                break;
            case "/undeploy":
                handleUndeploy(exchange);
                break;
            case "/hub":
                handleHubDeploy(exchange);
                break;
            case "/hub/reload":
                handleHubReload(exchange);
                break;
            default:
                sendJson(exchange, 404, errorResponse("Unknown endpoint: " + BASE_PATH + sub));
        }
    }

    private void handleList(HttpExchange exchange) throws IOException {
        List<Map<String, Object>> deployments = manager.listDeployments();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("count", deployments.size());
        result.put("deployments", deployments);
        sendJson(exchange, 200, result);
    }

    /**
     * POST /scripts/deploy
     * <pre>{"name": "my-bot", "sourcePath": "/path/to/src/"}</pre>
     * or
     * <pre>{"name": "my-bot", "hubPlugin": "MyPlugin", "hubDir": "/path/to/Microbot-Hub"}</pre>
     */
    private void handleDeploy(HttpExchange exchange) throws IOException {
        try {
            requirePost(exchange);
        } catch (HttpMethodException e) {
            sendJson(exchange, 405, errorResponse(e.getMessage()));
            return;
        }

        Map<String, Object> body = readJsonBody(exchange);
        String name = getString(body, "name");
        if (name == null || name.isEmpty()) {
            sendJson(exchange, 400, errorResponse("'name' is required."));
            return;
        }
        if (!isValidName(name)) {
            sendJson(exchange, 400, errorResponse("Invalid name. Use alphanumeric, hyphens, and underscores only."));
            return;
        }

        String hubPlugin = getString(body, "hubPlugin");
        if (hubPlugin != null && !hubPlugin.isEmpty()) {
            deployFromHub(exchange, name, hubPlugin, getString(body, "hubDir"));
            return;
        }

        String sourcePath = getString(body, "sourcePath");
        if (sourcePath == null || sourcePath.isEmpty()) {
            sendJson(exchange, 400, errorResponse("'sourcePath' or 'hubPlugin' is required."));
            return;
        }
        Path sourceDir = Path.of(sourcePath);
        if (!Files.isDirectory(sourceDir)) {
            sendJson(exchange, 400, errorResponse("sourcePath is not a directory: " + sourcePath));
            return;
        }

        deployFromSource(exchange, name, sourceDir);
    }

    /**
     * POST /scripts/deploy/hub
     * <pre>{"internalName": "MyPlugin", "name": "optional-deploy-name", "hubDir": "/path/to/Microbot-Hub"}</pre>
     */
    private void handleHubDeploy(HttpExchange exchange) throws IOException {
        try {
            requirePost(exchange);
        } catch (HttpMethodException e) {
            sendJson(exchange, 405, errorResponse(e.getMessage()));
            return;
        }

        Map<String, Object> body = readJsonBody(exchange);
        String internalName = getString(body, "internalName");
        if (internalName == null || internalName.isEmpty()) {
            internalName = getString(body, "hubPlugin");
        }
        if (internalName == null || internalName.isEmpty()) {
            sendJson(exchange, 400, errorResponse("'internalName' is required."));
            return;
        }

        String name = getString(body, "name");
        if (name == null || name.isEmpty()) {
            name = sanitizeDeploymentName(internalName);
        }
        if (!isValidName(name)) {
            sendJson(exchange, 400, errorResponse("Invalid deployment name derived from internalName."));
            return;
        }

        deployFromHub(exchange, name, internalName, getString(body, "hubDir"));
    }

    /**
     * POST /scripts/deploy/hub/reload
     * <pre>{"name": "my-bot"}</pre>
     */
    private void handleHubReload(HttpExchange exchange) throws IOException {
        handleReload(exchange);
    }

    /**
     * POST /scripts/deploy/reload
     * <pre>{"name": "my-bot"}</pre>
     */
    private void handleReload(HttpExchange exchange) throws IOException {
        try {
            requirePost(exchange);
        } catch (HttpMethodException e) {
            sendJson(exchange, 405, errorResponse(e.getMessage()));
            return;
        }

        Map<String, Object> body = readJsonBody(exchange);
        String name = getString(body, "name");
        if (name == null || name.isEmpty()) {
            sendJson(exchange, 400, errorResponse("'name' is required."));
            return;
        }

        try {
            DeployedScript deployment = manager.reload(name);
            sendJson(exchange, 200, deploymentResponse(deployment, "Reloaded successfully"));
        } catch (DynamicScriptManager.DeploymentException e) {
            log.warn("Reload '{}' failed: {}", name, e.getMessage());
            sendJson(exchange, 400, errorResponse(e.getMessage()));
        }
    }

    /**
     * POST /scripts/deploy/undeploy
     * <pre>{"name": "my-bot"}</pre>
     */
    private void handleUndeploy(HttpExchange exchange) throws IOException {
        try {
            requirePost(exchange);
        } catch (HttpMethodException e) {
            sendJson(exchange, 405, errorResponse(e.getMessage()));
            return;
        }

        Map<String, Object> body = readJsonBody(exchange);
        String name = getString(body, "name");
        if (name == null || name.isEmpty()) {
            sendJson(exchange, 400, errorResponse("'name' is required."));
            return;
        }

        try {
            manager.undeploy(name);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("success", true);
            result.put("name", name);
            result.put("message", "Undeployed successfully");
            sendJson(exchange, 200, result);
        } catch (DynamicScriptManager.DeploymentException e) {
            log.warn("Undeploy '{}' failed: {}", name, e.getMessage());
            sendJson(exchange, 400, errorResponse(e.getMessage()));
        }
    }

    private void deployFromHub(HttpExchange exchange, String name, String internalName, String hubDirOverride) throws IOException {
        Optional<Path> hubDir = MicrobotPluginHubPaths.resolveHubDirectory(hubDirOverride);
        if (hubDir.isEmpty()) {
            String hint = "Set -D" + MicrobotPluginHubConfig.PROP_HUB_DIR
                + "=/path/to/Microbot-Hub or pass hubDir in the request body.";
            sendJson(exchange, 400, errorResponse("Microbot-Hub directory is not configured. " + hint));
            return;
        }

        Optional<Path> sourceDir = MicrobotPluginHubPaths.resolvePluginSourceRoot(hubDir.get(), internalName);
        if (sourceDir.isEmpty()) {
            sendJson(exchange, 400, errorResponse(
                "No Java sources found for hub plugin '" + internalName + "' under " + hubDir.get()
            ));
            return;
        }

        deployFromSource(exchange, name, sourceDir.get(), hubDir.get().toString(), internalName);
    }

    private void deployFromSource(HttpExchange exchange, String name, Path sourceDir) throws IOException {
        deployFromSource(exchange, name, sourceDir, null, null);
    }

    private void deployFromSource(
        HttpExchange exchange,
        String name,
        Path sourceDir,
        String hubDir,
        String internalName
    ) throws IOException {
        try {
            DeployedScript deployment = manager.deploy(name, sourceDir);
            Map<String, Object> result = deploymentResponse(deployment, "Deployed successfully");
            result.put("sourcePath", sourceDir.toString());
            if (hubDir != null) {
                result.put("hubDir", hubDir);
            }
            if (internalName != null) {
                result.put("internalName", internalName);
            }
            sendJson(exchange, 200, result);
        } catch (DynamicScriptManager.DeploymentException e) {
            log.warn("Deploy '{}' failed: {}", name, e.getMessage());
            sendJson(exchange, 400, errorResponse(e.getMessage()));
        }
    }

    private Map<String, Object> deploymentResponse(DeployedScript deployment, String message) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("name", deployment.getName());
        result.put("message", message);
        result.put("deployedAt", deployment.getDeployedAt().toString());
        result.put("sourcePath", deployment.getSourcePath().toString());
        if (deployment.getPlugin() != null) {
            PluginDescriptor desc = deployment.getPlugin().getClass().getAnnotation(PluginDescriptor.class);
            result.put("plugin", desc != null ? desc.name() : deployment.getPlugin().getClass().getSimpleName());
        }
        return result;
    }

    private String sanitizeDeploymentName(String internalName) {
        return internalName.replaceAll("[^a-zA-Z0-9_-]", "-");
    }

    private String getString(Map<String, Object> body, String key) {
        Object val = body.get(key);
        return val instanceof String ? (String) val : null;
    }

    private boolean isValidName(String name) {
        return name.matches("[a-zA-Z0-9_-]+");
    }
}
