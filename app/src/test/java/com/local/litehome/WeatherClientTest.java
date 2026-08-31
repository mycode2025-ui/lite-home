package com.local.litehome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class WeatherClientTest {
    @Test public void parsesNestedCompactLocationResponse() {
        String json = "{\"code\":200,\"data\":{\"city\":\"\",\"province\":\"北京市\"}}";
        assertEquals("北京", WeatherClient.locationFromJson(json));
    }

    @Test public void parsesLocationResponseWithWhitespace() {
        String json = "{ \"data\": { \"city\" : \"石家庄市\", \"province\" : \"河北省\" } }";
        assertEquals("石家庄", WeatherClient.locationFromJson(json));
    }

    @Test public void parsesCurrentChineseWeatherResponse() {
        String json = "{\"province\":\"北京市\",\"city\":\"北京\","
                + "\"weather\":\"雾\",\"temperature\":20}";
        assertEquals("雾 20°C", WeatherClient.weatherFromJson(json));
    }

    @Test public void countyLevelCityTakesPriorityOverParentCity() {
        String json = "{\"province\":\"河北省\",\"city\":\"保定市\","
                + "\"district\":\"高碑店市\",\"adcode\":\"130684\","
                + "\"weather\":\"晴\",\"temperature\":24}";
        assertEquals("高碑店", WeatherClient.placeFromWeatherJson(json));
    }

    @Test public void districtSearchPrefersExactCountyCityOverSameNameStreet() {
        String json = "{\"total\":2,\"results\":["
                + "{\"name\":\"高碑店乡\",\"level\":\"street\",\"country\":\"中国\","
                + "\"country_code\":\"CN\",\"province\":\"北京市\",\"city\":\"北京城区\","
                + "\"district\":\"朝阳区\",\"street\":\"高碑店乡\",\"adcode\":\"110105\","
                + "\"center\":{\"lat\":39.8,\"lng\":116.5}},"
                + "{\"name\":\"高碑店市\",\"level\":\"district\",\"country\":\"中国\","
                + "\"country_code\":\"CN\",\"province\":\"河北省\",\"city\":\"保定市\","
                + "\"district\":\"高碑店市\",\"adcode\":\"130684\","
                + "\"center\":{\"lat\":39.3,\"lng\":115.8}}]}";
        WeatherClient.SearchResult result = WeatherClient.bestSearchResultFromJson(json, "高碑店");
        assertEquals("高碑店市", result.name);
        assertEquals("130684", result.adcode);
    }

    @Test public void pinyinWeatherFallbackProducesSearchableCountyCity() {
        String json = "{\"province\":\"河北省\",\"city\":\"保定市\","
                + "\"district\":\"高碑店市\",\"adcode\":\"130684\","
                + "\"weather\":\"晴\",\"temperature\":24}";
        WeatherClient.SearchResult result = WeatherClient.searchResultFromWeatherJson(json);
        assertEquals("高碑店市", result.name);
        assertEquals("130684", result.adcode);
    }

    @Test public void translatesEnglishWeatherWithoutChangingTemperature() {
        assertEquals("多云 +30°C", WeatherClient.translate("Partly cloudy +30°C"));
        assertEquals("小雨 +18°C", WeatherClient.translate("Light rain +18°C"));
    }

    @Test public void translatesExtendedConditionsAndHidesUnknownEnglish() {
        assertEquals("雷雨 +16°C", WeatherClient.translate("Moderate or heavy rain with thunder +16°C"));
        assertEquals("大雨 +20°C", WeatherClient.translate("Torrential rain shower +20°C"));
        assertEquals("阵雨 +30°C", WeatherClient.translate("Patchy rain nearby +30°C"));
        assertEquals("天气 +21°C", WeatherClient.translate("Unexpected service text +21°C"));
    }

    @Test public void classifiesWeatherIcons() {
        assertEquals(WeatherClient.ICON_SUNNY, WeatherClient.iconFor("晴 +25°C"));
        assertEquals(WeatherClient.ICON_RAIN, WeatherClient.iconFor("Rain shower +18°C"));
        assertEquals(WeatherClient.ICON_SNOW, WeatherClient.iconFor("小雪 -2°C"));
        assertEquals(WeatherClient.ICON_FOG, WeatherClient.iconFor("Mist +8°C"));
        assertEquals(WeatherClient.ICON_CLOUDY, WeatherClient.iconFor("天气暂不可用"));
    }
}
