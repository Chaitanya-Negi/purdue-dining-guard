
# Purdue Dining Guard

Purdue Dining Guard is a Java command-line application that retrieves and filters daily menu data from Purdue dining halls using the Purdue Dining API.

The goal is to make it easier for students to find food that fits their dietary restrictions without having to go through every menu item manually.

## The Problem

Finding food in a dining hall can take extra time when you have dietary restrictions or food allergies. The Purdue Dining app provides menu and allergen information, but students often have to open individual food items and check their information one by one.

For example, someone with a food allergy may have to check several dishes before finding something suitable.

I started this project to see if I could automate some of that process using the Purdue Dining API.

## How It Works

The program sends a request to the Purdue Dining API and receives menu data in JSON format. It then uses Gson to convert that data into Java objects.

The menu is organized into three main parts:

1. **Meals:** Meal periods such as breakfast, lunch, and dinner.
2. **Stations:** The different food stations within a dining hall.
3. **Items:** Individual food items and their available information, including vegetarian labels and allergen data.

Each food item is checked against the user's dietary restrictions and classified into one of three categories:

- **SAFE:** Items that pass the available dietary checks.
- **UNSAFE:** Items with a confirmed conflict with the user's restrictions.
- **UNKNOWN:** Items that could not be verified because of missing information or unsupported restrictions.

The results are displayed in the terminal and grouped by meal and station.

Users can provide allergen restrictions and vegetarian preferences through command-line arguments or save their preferences for future runs.

## Data Sources

- **Menu API (v2 REST):** Used to retrieve daily menus, including meals, stations, food items, and available allergen information.
- **Ingredient API (v3 GraphQL):** Used to retrieve ingredient text for individual food items when the user avoids beef or pork.

The v3 GraphQL endpoint is an internal API used by the Purdue Dining website. Since its availability and behavior could change, I plan to keep ingredient requests limited.

**Data limitations:** The API does not always return complete allergen information. For example, some items with `NutritionReady: false` may not have an allergen list. The list can also contain entries such as `Vegetarian` and `Vegan`, which are dietary labels rather than actual allergens.

The filtering system accounts for these limitations by using three possible results. Missing information and unsupported restrictions prevent an item from being classified as SAFE. A confirmed allergen match results in an UNSAFE classification. Items that cannot be verified are placed under UNKNOWN.

Beef and pork are checked by searching ingredient text for related keywords. If the ingredient text cannot be retrieved, the item is placed under UNKNOWN.

## System Architecture

![System Diagram](docs/system_diagram.png)

The current program works in the following order:

1. Parses command-line arguments and loads a saved profile if no dietary options are provided.
2. Sends an HTTP GET request to the Purdue Dining API.
3. Receives the menu data as a JSON response.
4. Uses Gson to parse the JSON.
5. Stores the information in Java objects for meals, stations, and items.
6. Checks each food item against the user's dietary restrictions, looking up ingredients for beef and pork restrictions.
7. Classifies items as SAFE, UNSAFE, or UNKNOWN.
8. Groups results by meal and station.
9. Displays the results and a filtering summary in the terminal.

Users can also save their dietary preferences locally for future runs.

## Tech Stack

- **Language:** Java
- **HTTP Requests:** Java `HttpClient`
- **JSON Parsing:** Gson
- **Data Source:** Purdue Dining API (v2 REST)
- **Ingredient Data Source:** Purdue Dining API (v3 GraphQL)
- **Local Storage:** Plain text profile file (`data/profile.txt`)
- **Interface:** Command-line application
- **Version Control:** Git and GitHub

## Setup & Usage

### Prerequisites

- Java JDK 25 (currently tested)
- Git
- Gson JAR dependency (placed in the `lib/` folder)

### 1. Clone the repository

```bash
git clone https://github.com/Chaitanya-Negi/purdue-dining-guard.git
cd purdue-dining-guard
```

### 2. Compile

From the project root, run:

```bash
javac -cp "lib/*" -d out src/*.java
```

### 3. Run

**Windows (PowerShell):**

```powershell
java -cp "out;lib/*" MenuFetcher
```

**macOS / Linux:**

```bash
java -cp "out:lib/*" MenuFetcher
```

The program currently uses the current date and retrieves the Earhart dining hall menu by default unless mentioned.

### Command-Line Arguments

| Argument | Description |
|---|---|
| `--hall <name>` | Selects the dining hall. Defaults to Earhart. |
| `--avoid <restrictions>` | Specifies restrictions to avoid, separated by commas. |
| `--vegetarian` | Enables vegetarian filtering. |
| `--save` | Saves the provided dietary preferences. |

For example, to avoid peanuts and milk while enabling vegetarian filtering:

**Windows (PowerShell):**

```powershell
java -cp "out;lib/*" MenuFetcher --avoid peanuts,milk --vegetarian --save
```

**macOS / Linux:**

```bash
java -cp "out:lib/*" MenuFetcher --avoid peanuts,milk --vegetarian --save
```

Saved preferences are stored in `data/profile.txt`. On subsequent runs, the application loads the saved profile automatically when no dietary options are provided through the command line. If you pass `--avoid` or `--vegetarian`, those options replace the saved profile for that run.

Using `--save` overwrites the whole saved profile with the options you provided. For example, saving with only `--avoid` also resets the vegetarian setting to off. `--save` does nothing if no dietary options are provided.

Allergens with more than one word must be wrapped in quotes:

```bash
java -cp "out:lib/*" MenuFetcher --avoid "tree nuts,milk"
```

### Supported Restrictions

The following allergens can currently be checked: coconut, eggs, fish, gluten, milk, peanuts, sesame, shellfish, soy, tree nuts, and wheat.

Beef and pork are also supported through ingredient keyword matching. Any other restriction is not supported yet. The program prints a warning, and affected items are listed under COULD NOT VERIFY instead of SAFE.

If the dining hall name is not recognized, the program prints an invalid dining hall message instead of a menu.

## Example Run

The following example shows the program running with the Wiley dining hall selected and beef excluded.

**Command (Windows PowerShell):**

```powershell
java -cp "out;lib/*" MenuFetcher --hall Wiley --avoid beef
```

```output
Using command-line options.

Location: Wiley
Date: 11/29/2026

Looking up ingredients, this may take a moment...

========== SAFE FOOD OPTIONS ==========

##################################
 DINNER
##################################

 > La Fonda
 ----------
     - Chicken Fajitas
     - Cilantro Green Rice
     - 5" Flour Tortilla
     - Seasoned Fried Potatoes
     - Queso Cheese Dip

 > Romeo & Parmesan
 ------------------
     - Rotini
     - GF Alfredo Sauce
     - Marinara Sauce
     - Shredded 3 Cheese Blend
     - Grated Parmesan Cheese
     - Crushed Red Pepper

 > Classic Flavors
 -----------------
     - Cruz's Macaroni Salad
     - Hot Dog Bun
     - Seasoned Curly Fries
     - Mixed Vegetables

 > Mozzarella Fresca
 -------------------
     - Cheese Pizza

 > Fresh Tastes
 --------------
     - Chamoy Sauce
     - Pineapple Chunks

 > Gluten Friendly
 -----------------
     - Pollock in Jalapeno Cream
     - Long Grain Rice
     - Mixed Vegetables

 > Delectables
 -------------
     - Lemon Meringue Pie
     - Chocolate Chip Cookie
     - Peanut Butter Cookie

 > Vegetarian
 ------------
     - Three Mushroom Stir Fry
     - Long Grain Rice

 > By Request
 ------------
     - GF Hamburger Bun
     - Vegetarian Burger
     - Vegan Shredded Mozzarella Cheese
     - GF White Bread
     - GF Double Chocolate Muffin
     - GF Blueberry Muffin
     - Homefree Chocolate Chip Brownie
     - Homefree Chocolate Chip Cookie

========== COULD NOT VERIFY ==========

##################################
 DINNER
##################################

 > La Fonda
 ----------
     - La Fonda Station

 > Classic Flavors
 -----------------
     - Hot Dog Bar

 > Fresh Tastes
 --------------
     - Salad Bar

 > By Request
 ------------
     - Italian Ice

========== FILTER SUMMARY ==========
SAFE: 34
UNSAFE: 2
UNKNOWN: 4
Total items: 40
```

## Development Roadmap

### Core Features

- [x] Set up the project structure.
- [x] Connect to the Purdue Dining API using Java `HttpClient`.
- [x] Retrieve daily menu data from the Earhart dining hall.
- [x] Add request headers and handle HTTP status errors.
- [x] Handle network failures and request timeouts.
- [x] Parse menu JSON into Java objects using Gson.
- [x] Model meals, stations, food items, and allergen information.
- [x] Implement allergen filtering.
- [x] Implement vegetarian filtering.
- [x] Add SAFE, UNSAFE, and UNKNOWN classifications.
- [x] Add command-line arguments for dining hall and dietary restrictions.
- [x] Display filtered food items grouped by meal and station.
- [x] Allow users to save and load dietary preferences.
- [x] Handle unsupported restrictions and invalid saved profiles.
- [x] Handle invalid dining hall names.
- [x] Retrieve ingredient information through the v3 GraphQL endpoint.
- [x] Add ingredient keyword filtering for beef and pork.
- [x] Add an example run with real terminal output.

### Planned

- [ ] Add more ingredient-based exclusions beyond beef and pork.
- [ ] Add a command-line argument for selecting a specific menu date.
- [ ] Add automated tests for filtering and profile management.
- [ ] Explore local caching to reduce repeated API requests.

## Development Notes

I originally started this project as a Python-based menu filtering idea. After looking into the Purdue Dining API, I decided to build it in Java instead.

While exploring the API, I found that the v2 REST endpoint provides menu information but does not include all the detailed ingredient information I needed. I also looked into the v3 GraphQL endpoint, which I now use to get ingredient text for beef and pork filtering.

The current version retrieves and parses menu data, filters food items based on available allergen and vegetarian information, and allows users to save their preferences.

## Demo

[Watch the video walkthrough on YouTube](https://www.youtube.com/watch?v=LcuURH-bA3w)

## Author

Chaitanya Negi

[GitHub Profile](https://github.com/Chaitanya-Negi) | [Project Repository](https://github.com/Chaitanya-Negi/purdue-dining-guard)
