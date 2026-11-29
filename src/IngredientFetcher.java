import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class IngredientFetcher {

    private static final String ENDPOINT =
            "https://api.hfs.purdue.edu/menus/v3/GraphQL";

    private static final String QUERY =
            "query ($id: Guid!) { itemByItemId(itemId: $id) { "
            + "itemId name ingredients isNutritionReady "
            + "components { itemId name isNutritionReady } } }";

    static class Response {
        Data data;
    }

    static class Data {
        ItemData itemByItemId;
    }

    static class ItemData {
        String itemId;
        String name;
        String ingredients;
        boolean isNutritionReady;
        List<Component> components;
    }

    static class Component {
        String itemId;
        String name;
        boolean isNutritionReady;
    }

    private final HttpClient client;
    private final Gson gson = new Gson();
    private final Map<String, String> cache = new HashMap<>();
    private int failedLookups = 0;

    public IngredientFetcher(HttpClient client) {
        this.client = client;
    }

    public int getFailedLookups() {
        return failedLookups;
    }

    // returns the ingredient text for an item or null if it is not available
    public String getIngredients(String itemId) {
        return lookup(itemId, true);
    }

    private String lookup(String itemId, boolean allowComponents) {

        if (itemId == null || itemId.isBlank()) {
            return null;
        }

        if (cache.containsKey(itemId)) {
            return cache.get(itemId);
        }

        String result = fetchIngredients(itemId, allowComponents);

        if (result == null) {
            failedLookups++;
        }

        cache.put(itemId, result);
        return result;
    }

    private String fetchIngredients(String itemId, boolean allowComponents) {

        ItemData item = fetchItem(itemId);

        if (item == null || !item.isNutritionReady) {
            return null;
        }

        if (item.ingredients != null && !item.ingredients.isBlank()) {
            return item.ingredients;
        }

        // in composite dishes combine the ingredients of every component
        if (allowComponents
                && item.components != null
                && !item.components.isEmpty()) {

            StringBuilder combined = new StringBuilder();

            for (Component component : item.components) {

                if (component == null) {
                    continue;
                }

                String text = lookup(component.itemId, false);

                if (text == null) {
                    return null;
                }

                combined.append(text).append("; ");
            }

            return combined.toString();
        }

        return null;
    }

    private ItemData fetchItem(String itemId) {

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", itemId);

        Map<String, Object> payload = new HashMap<>();
        payload.put("query", QUERY);
        payload.put("variables", variables);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(ENDPOINT))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(10))
                .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(payload)))
                .build();

        try {
            HttpResponse<String> response =
                    client.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() != 200) {
                return null;
            }

            Response parsed = gson.fromJson(response.body(), Response.class);

            if (parsed == null || parsed.data == null) {
                return null;
            }

            return parsed.data.itemByItemId;

        } catch (JsonSyntaxException | IOException e) {
            return null;

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }
}