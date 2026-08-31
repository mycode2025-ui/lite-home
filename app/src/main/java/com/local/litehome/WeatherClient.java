package com.local.litehome;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class WeatherClient {
    private static final int CONNECT_TIMEOUT_MS = 4_000;
    private static final int READ_TIMEOUT_MS = 6_000;
    private static final Pattern CITY = Pattern.compile("\\\"city\\\"\\s*:\\s*\\\"([^\\\"]*)\\\"");
    private static final Pattern DISTRICT = Pattern.compile("\\\"district\\\"\\s*:\\s*\\\"([^\\\"]*)\\\"");
    private static final Pattern PROVINCE = Pattern.compile("\\\"province\\\"\\s*:\\s*\\\"([^\\\"]*)\\\"");
    private static final Pattern ADCODE = Pattern.compile("\\\"adcode\\\"\\s*:\\s*\\\"([^\\\"]*)\\\"");
    private static final Pattern FULL_ADDRESS = Pattern.compile("\\\"fullAddress\\\"\\s*:\\s*\\\"([^\\\"]*)\\\"");
    private static final Pattern WEATHER = Pattern.compile("\\\"weather\\\"\\s*:\\s*\\\"([^\\\"]*)\\\"");
    private static final Pattern NUMBER_TEMPERATURE = Pattern.compile(
            "\\\"temperature\\\"\\s*:\\s*\\\"?([+-]?\\d+(?:\\.\\d+)?)\\\"?");
    private static final Pattern TEMPERATURE = Pattern.compile("[+-]?\\d+(?:\\.\\d+)?\\s*°[CF]", Pattern.CASE_INSENSITIVE);
    private static final Pattern HAN = Pattern.compile("[\\u3400-\\u9fff]");
    private static final Pattern DISTRICT_RESULT = Pattern.compile(
            "\\{\\s*\\\"name\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"\\s*,"
                    + "\\s*\\\"level\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"[\\s\\S]*?"
                    + "\\\"province\\\"\\s*:\\s*\\\"([^\\\"]*)\\\"[\\s\\S]*?"
                    + "\\\"city\\\"\\s*:\\s*\\\"([^\\\"]*)\\\"[\\s\\S]*?"
                    + "\\\"district\\\"\\s*:\\s*\\\"([^\\\"]*)\\\"[\\s\\S]*?"
                    + "\\\"adcode\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"[\\s\\S]*?\\}");

    static final int ICON_SUNNY = 0;
    static final int ICON_CLOUDY = 1;
    static final int ICON_RAIN = 2;
    static final int ICON_SNOW = 3;
    static final int ICON_THUNDER = 4;
    static final int ICON_FOG = 5;

    private WeatherClient() {}

    static Result fetch(String configuredCity, String cachedPlace) throws IOException {
        return fetch(configuredCity, "", cachedPlace);
    }

    static Result fetch(String configuredCity, String configuredAdcode, String cachedPlace)
            throws IOException {
        String place = configuredCity == null ? "" : configuredCity.trim();
        String adcode = configuredAdcode == null ? "" : configuredAdcode.trim();
        if (place.isEmpty()) {
            try {
                String response = read("https://uapis.cn/api/v1/misc/weather");
                String locatedPlace = placeFromWeatherJson(response);
                String locatedWeather = weatherFromJson(response);
                if (!locatedPlace.isEmpty() && !locatedWeather.isEmpty()) {
                    return new Result(locatedPlace, locatedWeather);
                }
            } catch (IOException ignored) {}
        }
        if (place.isEmpty()) {
            try {
                String location = read("https://ip.appworlds.cn/");
                place = locationFromJson(location);
            } catch (IOException ignored) {
                if (cachedPlace != null && !cachedPlace.trim().isEmpty()
                        && !"正在定位".equals(cachedPlace)) place = cachedPlace.trim();
                else throw ignored;
            }
        }
        if (place.isEmpty()) throw new IOException("无法定位天气城市");
        String weather = "";
        try {
            String query = adcode.isEmpty()
                    ? "city=" + URLEncoder.encode(place, StandardCharsets.UTF_8.name())
                    : "adcode=" + URLEncoder.encode(adcode, StandardCharsets.UTF_8.name());
            String response = read("https://uapis.cn/api/v1/misc/weather?" + query);
            String servicePlace = placeFromWeatherJson(response);
            if (!servicePlace.isEmpty()) place = servicePlace;
            weather = weatherFromJson(response);
        } catch (IOException ignored) {}
        if (weather.isEmpty()) {
            try {
                String encoded = URLEncoder.encode(place, StandardCharsets.UTF_8.name());
                weather = translate(read("https://wttr.in/" + encoded
                        + "?lang=zh&format=%C+%t").trim());
            } catch (IOException ignored) {}
        }
        // A slow weather service must not hide a successfully resolved city.
        if (weather.isEmpty()) weather = "天气暂不可用";
        return new Result(cleanPlace(place), weather);
    }

    static String placeFromWeatherJson(String json) {
        String district = cleanPlace(jsonField(json, DISTRICT));
        if (!district.isEmpty()) return district;
        String city = cleanPlace(jsonField(json, CITY));
        if (!city.isEmpty()) return city;
        return cleanPlace(jsonField(json, PROVINCE));
    }

    static SearchResult searchCity(String query) throws IOException {
        String normalized = query == null ? "" : query.trim();
        if (normalized.isEmpty()) throw new IOException("城市名为空");
        String response = read("https://uapis.cn/api/v1/misc/district?keywords="
                + URLEncoder.encode(normalized, StandardCharsets.UTF_8.name())
                + "&country=CN&limit=10");
        SearchResult result = bestSearchResultFromJson(response, normalized);
        if (result == null) {
            String weatherResponse = read("https://uapis.cn/api/v1/misc/weather?city="
                    + URLEncoder.encode(normalized, StandardCharsets.UTF_8.name()));
            result = searchResultFromWeatherJson(weatherResponse);
        }
        if (result == null) throw new IOException("未找到城市");
        return result;
    }

    static SearchResult searchResultFromWeatherJson(String json) {
        String district = jsonField(json, DISTRICT);
        String city = jsonField(json, CITY);
        String province = jsonField(json, PROVINCE);
        String adcode = jsonField(json, ADCODE);
        String name = district.isEmpty() ? city : district;
        if (name.isEmpty() || adcode.isEmpty()) return null;
        return new SearchResult(name, adcode, province, city, district);
    }

    static SearchResult bestSearchResultFromJson(String json, String query) {
        Matcher matcher = DISTRICT_RESULT.matcher(json == null ? "" : json);
        SearchResult best = null;
        int bestScore = Integer.MIN_VALUE;
        String wanted = cleanPlace(query);
        while (matcher.find()) {
            String name = matcher.group(1).trim();
            String level = matcher.group(2).trim();
            String province = matcher.group(3).trim();
            String city = matcher.group(4).trim();
            String district = matcher.group(5).trim();
            String adcode = matcher.group(6).trim();
            int score = cleanPlace(name).equals(wanted) ? 100 : 0;
            if ("district".equals(level) || "city".equals(level)) score += 20;
            else if ("street".equals(level)) score -= 10;
            if (name.contains(query)) score += 5;
            if (score > bestScore) {
                bestScore = score;
                best = new SearchResult(name, adcode, province, city, district);
            }
        }
        return best;
    }

    static String jsonField(String json, Pattern pattern) {
        if (json == null) return "";
        Matcher matcher = pattern.matcher(json);
        return matcher.find() ? matcher.group(1).trim() : "";
    }

    static String locationFromJson(String json) {
        String city = cleanPlace(jsonField(json, CITY));
        String province = cleanPlace(jsonField(json, PROVINCE));
        String address = jsonField(json, FULL_ADDRESS);
        if (!city.isEmpty()) return city;
        if (!province.isEmpty()) return province;
        if (address.contains("北京市")) return "北京";
        if (address.contains("上海市")) return "上海";
        if (address.contains("天津市")) return "天津";
        if (address.contains("重庆市")) return "重庆";
        return "";
    }

    static String weatherFromJson(String json) {
        String condition = jsonField(json, WEATHER);
        Matcher temperature = NUMBER_TEMPERATURE.matcher(json == null ? "" : json);
        boolean hasTemperature = temperature.find();
        if (condition.isEmpty() && !hasTemperature) return "";
        String value = hasTemperature ? temperature.group(1) + "°C" : "";
        return translate((condition + " " + value).trim());
    }

    static String cleanPlace(String value) {
        if (value == null) return "";
        return value.trim().replaceFirst(
                "(特别行政区|维吾尔自治区|壮族自治区|回族自治区|自治区|省|市)$", "");
    }

    static String translate(String value) {
        if (value == null) return "";
        String trimmed = value.trim();
        Matcher temperatureMatcher = TEMPERATURE.matcher(trimmed);
        String temperature = temperatureMatcher.find() ? temperatureMatcher.group().replace(" ", "") : "";
        String condition = TEMPERATURE.matcher(trimmed).replaceAll("").trim();
        String translated = translateCondition(condition);
        return temperature.isEmpty() ? translated : (translated + " " + temperature).trim();
    }

    private static String translateCondition(String condition) {
        if (condition == null || condition.trim().isEmpty()) return "天气";
        String normalized = condition.trim();
        String lower = normalized.toLowerCase(Locale.ROOT);
        if (lower.contains("thunder")) return "雷雨";
        if (lower.contains("blizzard") || lower.contains("snow")
                || lower.contains("sleet") || lower.contains("ice pellet")) return "雪";
        if (lower.contains("freezing rain") || lower.contains("freezing drizzle")) return "冻雨";
        if (lower.contains("torrential") || lower.contains("heavy rain")) return "大雨";
        if (lower.contains("moderate rain")) return "中雨";
        if (lower.contains("light rain") || lower.contains("drizzle")) return "小雨";
        if (lower.contains("rain") || lower.contains("shower")) return "阵雨";
        if (lower.contains("fog") || lower.contains("mist")) return "雾";
        if (lower.contains("overcast")) return "阴";
        if (lower.contains("cloud")) return "多云";
        if (lower.contains("sunny") || lower.contains("clear")) return "晴";
        if (HAN.matcher(normalized).find()) {
            String withoutEnglish = normalized.replaceAll("[A-Za-z]+", "")
                    .replaceAll("\\s+", " ").trim();
            return withoutEnglish.isEmpty() ? "天气" : withoutEnglish;
        }
        // Do not leak an unrecognised English service description into the Chinese TV UI.
        return "天气";
    }

    static int iconFor(String value) {
        String text = translate(value);
        if (text.contains("雷")) return ICON_THUNDER;
        if (text.contains("雪") || text.contains("冰")) return ICON_SNOW;
        if (text.contains("雨")) return ICON_RAIN;
        if (text.contains("雾") || text.contains("霾")) return ICON_FOG;
        if (text.contains("阴") || text.contains("云")) return ICON_CLOUDY;
        return text.contains("晴") ? ICON_SUNNY : ICON_CLOUDY;
    }

    private static String read(String address) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
        connection.setReadTimeout(READ_TIMEOUT_MS);
        connection.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9");
        connection.setRequestProperty("User-Agent", "LiteHome/4.0 Android-TV");
        try {
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) throw new IOException("HTTP " + status);
            StringBuilder body = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                    connection.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null && body.length() < 64 * 1024) {
                    if (body.length() > 0) body.append('\n');
                    body.append(line);
                }
            }
            return body.toString();
        } finally {
            connection.disconnect();
        }
    }

    static final class Result {
        final String place;
        final String weather;
        Result(String place, String weather) {
            this.place = place;
            this.weather = weather;
        }
    }

    static final class SearchResult {
        final String name;
        final String adcode;
        final String province;
        final String city;
        final String district;

        SearchResult(String name, String adcode, String province, String city, String district) {
            this.name = name;
            this.adcode = adcode;
            this.province = province;
            this.city = city;
            this.district = district;
        }
    }
}
