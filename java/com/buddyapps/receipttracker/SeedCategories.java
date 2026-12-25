package com.buddyapps.receipttracker;

/** Default spending categories and the keywords used by the rule-based auto-categoriser. */
class SeedCategories {
    private static final String SEP = "\u001F";

    static final String[] NAMES = {
            "Groceries", "Dining", "Transport", "Fuel", "Shopping", "Home & Utilities",
            "Health", "Entertainment", "Travel", "Subscriptions", "Personal Care", "Education",
            "Gifts & Donations", "Fees & Charges", "Other", "Uncategorized",
    };

    /** Material Icons ligature names (all present in the bundled MaterialIcons-Regular font). */
    static final String[] ICONS = {
            "local_grocery_store", "restaurant", "directions_bus", "local_gas_station", "shopping_bag",
            "home", "local_hospital", "movie", "flight", "subscriptions", "spa", "school",
            "card_giftcard", "account_balance", "category", "help_outline",
    };

    static final String[] COLORS = {
            "chart-6", "chart-8", "chart-3", "chart-9", "chart-11", "chart-5",
            "chart-10", "chart-1", "chart-4", "chart-2", "chart-12", "chart-7",
            "chart-11", "chart-12", "neutral", "neutral",
    };

    private static String join(String... words) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            if (i > 0) sb.append(SEP);
            sb.append(words[i]);
        }
        return sb.toString();
    }

    static final String[] KEYWORDS = {
            join("grocery", "groceries", "supermarket", "hypermarket", "carrefour", "walmart", "aldi",
                    "lidl", "tesco", "kroger", "whole foods", "trader joe", "safeway", "publix", "monoprix",
                    "auchan", "food market", "fresh market"),
            join("restaurant", "cafe", "caf\u00e9", "coffee", "starbucks", "mcdonald", "burger", "pizza",
                    "bakery", "bistro", "diner", "grill", "sushi", "doordash", "uber eats", "deliveroo",
                    "dunkin", "chipotle", "taqueria", "bar ", "pub "),
            join("uber", "lyft", "taxi", "bolt", "metro", "transit", "parking", "toll", "bus ticket",
                    "train ticket", "ferry", "car rental", "avis", "hertz"),
            join("shell", "bp ", "chevron", "exxon", "mobil", "totalenergies", "gas station", "fuel",
                    "petrol", "diesel", "gasoline"),
            join("amazon", "ebay", "etsy", "clothing", "zara", "h&m", "uniqlo", "ikea", "target",
                    "mall", "department store", "electronics", "apple store"),
            join("rent", "electricity", "water bill", "internet", "utility", "utilities", "telecom",
                    "mobile plan", "insurance", "mortgage", "gas bill", "property"),
            join("pharmacy", "cvs", "walgreens", "clinic", "hospital", "dentist", "dental", "doctor",
                    "medical", "lab ", "optical", "optometrist"),
            join("cinema", "movie", "theater", "theatre", "concert", "festival", "museum", "bowling",
                    "arcade", "steam", "playstation", "xbox"),
            join("hotel", "airline", "flight", "airport", "booking", "airbnb", "expedia", "resort",
                    "lufthansa", "ryanair", "easyjet", "marriott", "hilton", "cruise"),
            join("netflix", "spotify", "disney+", "hulu", "youtube premium", "icloud", "google one",
                    "adobe", "microsoft 365", "amazon prime", "dropbox", "notion", "chatgpt"),
            join("salon", "barber", "haircut", "gym", "fitness", "spa", "massage", "nails", "sephora",
                    "ulta", "cosmetics"),
            join("tuition", "course", "udemy", "coursera", "university", "college", "textbook",
                    "bookstore", "school", "training", "workshop"),
            join("donation", "donate", "charity", "gift", "flowers", "greeting card", "red cross", "unicef"),
            join("bank fee", "bank", "fee", "fees", "service charge", "atm fee", "interest charge",
                    "late fee", "monthly fee", "commission", "account maintenance"),
            "",
            "",
    };
}
