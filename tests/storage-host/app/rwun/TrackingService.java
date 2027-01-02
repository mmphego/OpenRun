package app.rwun;

import android.content.Context;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONObject;

/** Host adapter for reading synthetic route fixtures without a running Android service. */
final class TrackingService {
  static List<ActivityFiles.Sample> readRoute(Context context, String name) throws Exception {
    var samples = new ArrayList<ActivityFiles.Sample>();
    for (String line : Files.readAllLines(context.getFileStreamPath(name).toPath())) {
      var point = new JSONObject(line);
      samples.add(new ActivityFiles.Sample(point.getDouble("lat"), point.getDouble("lon"),
          point.getLong("time"), point.optInt("hr"), point.optInt("segment")));
    }
    return samples;
  }
}
