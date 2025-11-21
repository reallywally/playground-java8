package org.example;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public class GsonTest {
    public static void main(String[] args) {
        String json = "{\"ops\":[{\"insert\":\"text\\n\"}]}";

        JsonObject obj = JsonParser.parseString(json).getAsJsonObject();
        JsonArray ops = obj.getAsJsonArray("ops");

        for (JsonElement e : ops) {
            String text = e.getAsJsonObject()
                    .get("insert")
                    .getAsString();
            System.out.println(text);
        }
    }
}
