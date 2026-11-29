import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.ArrayList;
import java.util.Objects;

import com.google.gson.JsonSyntaxException;

public class MenuFetcher {

    static class Options {
        String hall = "Earhart";
        List<String> avoid = new ArrayList<>();
        boolean requireVegetarian = false;
        boolean dietaryOptionsProvided = false;
        boolean saveProfile = false;
    }

    static class MealResults {
        String mealName;
        List<StationResults> stations = new ArrayList<>();

        MealResults(String mealName) {
            this.mealName = mealName;
        }
    }

    static class StationResults {
        String stationName;
        List<MenuParser.Item> items = new ArrayList<>();

        StationResults(String stationName) {
            this.stationName = stationName;
        }
    }

    // read command line arguments
    private static Options parseArguments(String[] args) {

        Options options = new Options();

        for (int i = 0; i < args.length; i++) {

            if (args[i].equals("--hall")) {

                if (i + 1 >= args.length || args[i + 1].startsWith("--")) {
                    throw new IllegalArgumentException(
                            "Missing value for --hall"
                    );
                }

                options.hall = args[++i].trim();

                if (options.hall.isBlank()) {
                    throw new IllegalArgumentException(
                            "Hall cannot be empty"
                    );
                }

            } else if (args[i].equals("--avoid")) {

                if (i + 1 >= args.length || args[i + 1].startsWith("--")) {
                    throw new IllegalArgumentException(
                            "Missing value for --avoid"
                    );
                }

                options.dietaryOptionsProvided = true;

                String restrictions = args[++i];

                for (String restriction : restrictions.split(",")) {

                    restriction = restriction.trim().toLowerCase();

                    if (restriction.equals("vegetarian")) {
                        throw new IllegalArgumentException(
                                "Use --vegetarian instead of --avoid vegetarian"
                        );
                    }

                    if (!restriction.isEmpty()
                            && !options.avoid.contains(restriction)) {
                        options.avoid.add(restriction);
                    }
                }

            } else if (args[i].equals("--vegetarian")) {

                options.dietaryOptionsProvided = true;
                options.requireVegetarian = true;

            } else if (args[i].equals("--save")) {

                options.saveProfile = true;

            } else {

                throw new IllegalArgumentException(
                        "Unknown argument: " + args[i]
                );
            }
        }

        return options;
    }

    public static void main(String[] args) {

        Options options;

        try {
            options = parseArguments(args);

        } catch (IllegalArgumentException e) {
            System.out.println("Error: " + e.getMessage());
            System.out.println(
                    "Usage: MenuFetcher --hall <name> "
                    + "--avoid <allergen1,allergen2> --vegetarian --save"
            );
            return;
        }

        // load the saved profile if no dietary options were provided
        boolean savedProfileLoaded = false;

        if (!options.dietaryOptionsProvided) {
            savedProfileLoaded = ProfileManager.loadProfile(options);
        }

        // save the profile only if dietary options are provided
        if (options.saveProfile) {

            if (!options.dietaryOptionsProvided) {
                System.out.println(
                        "No dietary restrictions provided. Profile was not saved."
                );

            } else {
                try {
                    ProfileManager.saveProfile(
                            options.avoid,
                            options.requireVegetarian
                    );

                    System.out.println("Dietary profile saved.");

                } catch (IOException e) {
                    System.out.println(
                            "Error: Unable to save dietary profile."
                    );
                }
            }
        }

        // which settings used
        if (options.dietaryOptionsProvided) {
            System.out.println("Using command-line options.");

        } else if (savedProfileLoaded) {

            if (!options.avoid.isEmpty() && options.requireVegetarian) {
                System.out.println(
                        "Using saved profile: avoid "
                        + options.avoid + ", vegetarian."
                );

            } else if (!options.avoid.isEmpty()) {
                System.out.println(
                        "Using saved profile: avoid " + options.avoid + "."
                );

            } else if (options.requireVegetarian) {
                System.out.println("Using saved profile: vegetarian.");

            } else {
                System.out.println(
                        "Using saved profile: no dietary restrictions."
                );
            }

        } else {
            System.out.println("No dietary restrictions provided.");
        }

        // today's date
        String today = LocalDate.now().format(
                DateTimeFormatter.ofPattern("yyyy-MM-dd")
        );

        String encodedHall = URLEncoder.encode(
                options.hall,
                StandardCharsets.UTF_8
        ).replace("+", "%20");

        String url = "https://api.hfs.purdue.edu/menus/v2/locations/"
                + encodedHall + "/" + today;

        List<String> unsupportedRestrictions =
                MenuFilter.getUnsupportedRestrictions(options.avoid);

        if (!unsupportedRestrictions.isEmpty()) {
            System.out.println(
                    "Warning: Cannot check these restrictions: "
                    + unsupportedRestrictions
                    + ". \nSAFE will be empty; items will be listed under UNSAFE or COULD NOT VERIFY."
            );
        }

        HttpClient client = HttpClient.newHttpClient();

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build();

        try {
            HttpResponse<String> response =
                    client.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() == 500) {
                System.out.println(
                        "Error: Invalid dining hall name. "
                        + "Please check the hall name and try again."
                );
                return;
            }

            if (response.statusCode() != 200) {
                System.out.println("Error: Unable to retrieve menu data.");
                return;
            }

            String body = response.body();

            try {
                MenuParser.Menu menu = MenuParser.parseMenu(body);

                if (menu == null) {
                    System.out.println("Error: The API returned an empty menu.");
                    return;
                }

                System.out.println("\nLocation: " + menu.Location);
                System.out.println("Date: " + menu.Date);

                if (menu.Meals == null || menu.Meals.isEmpty()) {
                    System.out.println("No meal data available.");
                    return;
                }

                // ingredient lookups are only needed for beef, pork, etc.
                boolean needsIngredients =
                        MenuFilter.hasIngredientRestrictions(options.avoid);

                IngredientFetcher ingredientFetcher =
                        new IngredientFetcher(client);

                if (needsIngredients) {
                    System.out.println(
                            "\nLooking up ingredients, this may take a moment..."
                    );
                }

                // store filtering results before printing
                List<MealResults> safeItems = new ArrayList<>();
                List<MealResults> unknownItems = new ArrayList<>();

                int safeCount = 0;
                int unsafeCount = 0;
                int unknownCount = 0;

                // check every meal
                for (MenuParser.Meal meal : menu.Meals) {

                    if (meal == null || meal.Stations == null) {
                        continue;
                    }

                    // check every station
                    for (MenuParser.Station station : meal.Stations) {

                        if (station == null || station.Items == null) {
                            continue;
                        }

                        // check every food item
                        for (MenuParser.Item item : station.Items) {

                            // apply dietary restrictions
                            MenuFilter.FilterResult result =
                                    MenuFilter.checkItem(
                                            item,
                                            options.avoid,
                                            options.requireVegetarian
                                    );

                            // look up ingredients only when it can change the result
                            if (needsIngredients
                                    && item != null
                                    && item.NutritionReady
                                    && result != MenuFilter.FilterResult.UNSAFE) {

                                String ingredientText =
                                        ingredientFetcher.getIngredients(item.ID);

                                result = MenuFilter.checkItem(
                                        item,
                                        options.avoid,
                                        options.requireVegetarian,
                                        ingredientText
                                );
                            }

                            switch (result) {
                                case SAFE:
                                    safeCount++;
                                    addItem(
                                            safeItems,
                                            meal.Name,
                                            station.Name,
                                            item
                                    );
                                    break;

                                case UNSAFE:
                                    unsafeCount++;
                                    break;

                                case UNKNOWN:
                                    unknownCount++;
                                    addItem(
                                            unknownItems,
                                            meal.Name,
                                            station.Name,
                                            item
                                    );
                                    break;
                            }
                        }
                    }
                }

                // print safe items
                System.out.println("\n========== SAFE FOOD OPTIONS ==========");
                printResults(safeItems);

                // print unknown items
                System.out.println("\n========== COULD NOT VERIFY ==========");
                printResults(unknownItems);

                // summary
                System.out.println("\n========== FILTER SUMMARY ==========");
                System.out.println("SAFE: " + safeCount);
                System.out.println("UNSAFE: " + unsafeCount);
                System.out.println("UNKNOWN: " + unknownCount);

                System.out.println("Total items: "
                        + (safeCount + unsafeCount + unknownCount));

                if (ingredientFetcher.getFailedLookups() > 0) {
                    System.out.println(
                            "Ingredient lookups that failed: "
                            + ingredientFetcher.getFailedLookups()
                    );
                }

            } catch (JsonSyntaxException e) {
                System.out.println("Error: The API returned invalid JSON.");
            }

        } catch (HttpTimeoutException e) {
            System.out.println("Error: The request timed out.");

        } catch (IOException e) {
            System.out.println("Error: Unable to connect to the Purdue Dining API.");

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            System.out.println("Error: The API request was interrupted.");
        }
    }

    // add an item to its meal and station
    private static void addItem(
            List<MealResults> results,
            String mealName,
            String stationName,
            MenuParser.Item item) {

        MealResults mealResult = null;

        for (MealResults meal : results) {
            if (Objects.equals(meal.mealName, mealName)) {
                mealResult = meal;
                break;
            }
        }

        if (mealResult == null) {
            mealResult = new MealResults(mealName);
            results.add(mealResult);
        }

        StationResults stationResult = null;

        for (StationResults station : mealResult.stations) {
            if (Objects.equals(station.stationName, stationName)) {
                stationResult = station;
                break;
            }
        }

        if (stationResult == null) {
            stationResult = new StationResults(stationName);
            mealResult.stations.add(stationResult);
        }

        stationResult.items.add(item);
    }

    // print grouped results
    private static void printResults(List<MealResults> results) {

        if (results.isEmpty()) {
            System.out.println("No items to display.");
            return;
        }

        for (MealResults meal : results) {

            String mealName = meal.mealName;

            if (mealName == null || mealName.isBlank()) {
                mealName = "Unknown meal";
            }

            System.out.println();
            System.out.println("##################################");
            System.out.println("  " + mealName.toUpperCase());
            System.out.println("##################################");

            for (StationResults station : meal.stations) {

                String stationName = station.stationName;

                if (stationName == null || stationName.isBlank()) {
                    stationName = "Unknown station";
                }

                System.out.println();
                System.out.println("  > " + stationName);
                System.out.println("  " + "-".repeat(stationName.length() + 2));

                for (MenuParser.Item item : station.items) {

                    String itemName;

                    if (item == null || item.Name == null) {
                        itemName = "Unknown item";
                    } else {
                        itemName = item.Name;
                    }

                    System.out.println("      - " + itemName);
                }
            }
        }
    }
}