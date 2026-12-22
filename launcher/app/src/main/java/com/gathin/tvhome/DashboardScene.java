package com.gathin.tvhome;

import android.animation.ObjectAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Dashboard screensaver: weather and air quality on the left, an analog clock in
 * the centre, and rotating Unsplash photos on the right. Data refreshes slowly
 * and the screen leaves the network alone when dreaming stops.
 */
final class DashboardScene {
    private static final String WEATHER_URL =
            "https://api.open-meteo.com/v1/forecast?latitude=43.7315&longitude=-79.7624"
                    + "&current=temperature_2m,weather_code"
                    + "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max,sunrise,sunset"
                    + "&timezone=America%2FToronto&forecast_days=1";
    private static final String AIR_URL =
            "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=43.7315&longitude=-79.7624"
                    + "&current=pm2_5,us_aqi&timezone=America%2FToronto";
    private static final String[] PHOTOS = {
            "https://images.unsplash.com/photo-1519681393784-d120267933ba?auto=format&fit=crop&w=1200&q=80",
            "https://images.unsplash.com/photo-1506905925346-21bda4d32df4?auto=format&fit=crop&w=1200&q=80",
            "https://images.unsplash.com/photo-1470071459604-3b5ec3a7fe05?auto=format&fit=crop&w=1200&q=80",
            "https://images.unsplash.com/photo-1501785888041-af3ef285b470?auto=format&fit=crop&w=1200&q=80"
    };
    private static final long WEATHER_REFRESH_MS = 15L * 60 * 1000;
    private static final long PHOTO_ROTATE_MS = 60L * 1000;
    private static final long DATE_TICK_MS = 30L * 1000;
    private static final int MAX_DOWNLOAD = 5 * 1024 * 1024;

    private final Handler main = new Handler(Looper.getMainLooper());
    private ExecutorService io = Executors.newSingleThreadExecutor();
    private final Random random = new Random();

    private final DreamClockView clock;
    private final TextView date;
    private final TextView temp;
    private final TextView condition;
    private final TextView hiLo;
    private final TextView rain;
    private final TextView sunrise;
    private final TextView sunset;
    private final TextView aqiValue;
    private final TextView aqiLabel;
    private final TextView aqiPm;
    private final ImageView photo;

    private int weatherGeneration;
    private int photoGeneration;
    private int photoIndex = -1;
    private Bitmap currentPhoto;
    private boolean started;

    private final Runnable weatherTick = new Runnable() {
        @Override
        public void run() {
            fetchWeather();
            if (started) main.postDelayed(this, WEATHER_REFRESH_MS);
        }
    };
    private final Runnable photoTick = new Runnable() {
        @Override
        public void run() {
            loadNextPhoto();
            if (started) main.postDelayed(this, PHOTO_ROTATE_MS);
        }
    };
    private final Runnable dateTick = new Runnable() {
        @Override
        public void run() {
            updateDate();
            if (started) main.postDelayed(this, DATE_TICK_MS);
        }
    };

    DashboardScene(View root) {
        clock = root.findViewById(R.id.dreamClock);
        date = root.findViewById(R.id.dreamDate);
        temp = root.findViewById(R.id.wxTemp);
        condition = root.findViewById(R.id.wxCond);
        hiLo = root.findViewById(R.id.wxHiLo);
        rain = root.findViewById(R.id.wxRain);
        sunrise = root.findViewById(R.id.wxSunrise);
        sunset = root.findViewById(R.id.wxSunset);
        aqiValue = root.findViewById(R.id.aqiValue);
        aqiLabel = root.findViewById(R.id.aqiLabel);
        aqiPm = root.findViewById(R.id.aqiPm);
        photo = root.findViewById(R.id.dreamPhoto);
        photoIndex = random.nextInt(PHOTOS.length);
    }

    void start() {
        if (io.isShutdown()) io = Executors.newSingleThreadExecutor();
        started = true;
        clock.start();
        updateDate();
        main.removeCallbacks(weatherTick);
        main.removeCallbacks(photoTick);
        main.removeCallbacks(dateTick);
        main.post(weatherTick);
        main.post(photoTick);
        main.postDelayed(dateTick, DATE_TICK_MS);
    }

    void stop() {
        started = false;
        weatherGeneration++;
        photoGeneration++;
        main.removeCallbacksAndMessages(null);
        clock.stop();
        io.shutdownNow();
        photo.setImageDrawable(null);
        if (currentPhoto != null) {
            currentPhoto.recycle();
            currentPhoto = null;
        }
    }

    private void updateDate() {
        date.setText(new SimpleDateFormat("EEE dd", Locale.getDefault())
                .format(new Date()).toUpperCase(Locale.ROOT));
    }

    private void fetchWeather() {
        final int gen = ++weatherGeneration;
        io.execute(() -> {
            WeatherData data = null;
            try {
                data = loadWeatherData();
            } catch (Exception ignored) {
                // keep the last values on screen when the network is down
            }
            final WeatherData result = data;
            main.post(() -> {
                if (!started || gen != weatherGeneration || result == null) return;
                applyWeather(result);
            });
        });
    }

    private static final class WeatherData {
        float temperature;
        int weatherCode;
        float high;
        float low;
        int rainChance;
        String sunrise = "";
        String sunset = "";
        Integer aqi;
        Float pm25;
    }

    private WeatherData loadWeatherData() throws Exception {
        WeatherData data = new WeatherData();
        JSONObject w = new JSONObject(new String(download(WEATHER_URL), "UTF-8"));
        JSONObject current = w.getJSONObject("current");
        data.temperature = (float) current.getDouble("temperature_2m");
        data.weatherCode = current.getInt("weather_code");
        JSONObject daily = w.getJSONObject("daily");
        JSONArray highs = daily.getJSONArray("temperature_2m_max");
        JSONArray lows = daily.getJSONArray("temperature_2m_min");
        JSONArray rains = daily.getJSONArray("precipitation_probability_max");
        JSONArray rises = daily.getJSONArray("sunrise");
        JSONArray sets = daily.getJSONArray("sunset");
        data.high = (float) highs.getDouble(0);
        data.low = (float) lows.getDouble(0);
        data.rainChance = rains.isNull(0) ? 0 : rains.getInt(0);
        data.sunrise = formatClock(rises.getString(0));
        data.sunset = formatClock(sets.getString(0));
        try {
            JSONObject air = new JSONObject(new String(download(AIR_URL), "UTF-8"));
            JSONObject airCurrent = air.getJSONObject("current");
            if (!airCurrent.isNull("us_aqi")) data.aqi = (int) Math.round(airCurrent.getDouble("us_aqi"));
            if (!airCurrent.isNull("pm2_5")) data.pm25 = (float) airCurrent.getDouble("pm2_5");
        } catch (Exception ignored) {
            // air quality is optional
        }
        return data;
    }

    private void applyWeather(WeatherData d) {
        temp.setText(Math.round(d.temperature) + "°C");
        condition.setText(conditionFor(d.weatherCode));
        hiLo.setText("H " + Math.round(d.high) + "°   L " + Math.round(d.low) + "°");
        rain.setText(d.rainChance + "%");
        sunrise.setText(d.sunrise);
        sunset.setText(d.sunset);
        if (d.aqi != null) {
            int aqi = d.aqi;
            aqiValue.setText(String.valueOf(aqi));
            String label;
            int color;
            if (aqi <= 50) {
                label = "Good";
                color = 0xFF6FE7C8;
            } else if (aqi <= 100) {
                label = "Moderate";
                color = 0xFFFFC857;
            } else if (aqi <= 150) {
                label = "Unhealthy for sensitive groups";
                color = 0xFFFF9F43;
            } else if (aqi <= 200) {
                label = "Unhealthy";
                color = 0xFFFF5E5E;
            } else if (aqi <= 300) {
                label = "Very unhealthy";
                color = 0xFFC084FC;
            } else {
                label = "Hazardous";
                color = 0xFFFF4D6A;
            }
            aqiLabel.setText(label);
            aqiLabel.setTextColor(color);
        }
        if (d.pm25 != null) {
            aqiPm.setText("PM2.5 " + Math.round(d.pm25) + " µg/m³");
        }
    }

    private static String formatClock(String iso) {
        try {
            LocalDateTime time = LocalDateTime.parse(iso);
            String out = time.format(DateTimeFormatter.ofPattern("h:mma", Locale.US)).toLowerCase(Locale.ROOT);
            return out;
        } catch (Exception e) {
            return iso.length() >= 16 ? iso.substring(11, 16) : iso;
        }
    }

    private static String conditionFor(int code) {
        if (code == 0) return "Clear sky";
        if (code == 1) return "Mainly clear";
        if (code == 2) return "Partly cloudy";
        if (code == 3) return "Overcast";
        if (code == 45 || code == 48) return "Fog";
        if (code >= 51 && code <= 57) return "Drizzle";
        if (code >= 61 && code <= 67) return "Rain";
        if (code >= 71 && code <= 77) return "Snow";
        if (code >= 80 && code <= 82) return "Rain showers";
        if (code == 85 || code == 86) return "Snow showers";
        if (code >= 95) return "Thunderstorm";
        return "Cloudy";
    }

    private void loadNextPhoto() {
        final int gen = ++photoGeneration;
        photoIndex = (photoIndex + 1) % PHOTOS.length;
        final String url = PHOTOS[photoIndex];
        io.execute(() -> {
            Bitmap bitmap = null;
            try {
                byte[] bytes = download(url);
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
                BitmapFactory.Options options = new BitmapFactory.Options();
                int sample = 1;
                while (bounds.outWidth / (sample * 2) >= 900 && bounds.outHeight / (sample * 2) >= 900) {
                    sample *= 2;
                }
                options.inSampleSize = sample;
                bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
            } catch (Exception ignored) {
                // keep the current photo
            }
            final Bitmap result = bitmap;
            main.post(() -> {
                if (!started || gen != photoGeneration || result == null) {
                    if (result != null) result.recycle();
                    return;
                }
                applyPhoto(result);
            });
        });
    }

    private void applyPhoto(Bitmap bitmap) {
        Bitmap old = currentPhoto;
        currentPhoto = bitmap;
        photo.setImageBitmap(bitmap);
        photo.setAlpha(0f);
        ObjectAnimator.ofFloat(photo, "alpha", 0f, 1f).setDuration(1200L).start();
        if (old != null) old.recycle();
    }

    private byte[] download(String url) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(8000);
        connection.setInstanceFollowRedirects(true);
        connection.setRequestProperty("User-Agent", "CleanYourTV-Dashboard/1.0");
        try {
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) throw new IllegalStateException("HTTP " + code);
            try (InputStream input = connection.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int read;
                int total = 0;
                while ((read = input.read(buffer)) != -1) {
                    total += read;
                    if (total > MAX_DOWNLOAD) throw new IllegalStateException("too large");
                    out.write(buffer, 0, read);
                }
                return out.toByteArray();
            }
        } finally {
            connection.disconnect();
        }
    }
}
