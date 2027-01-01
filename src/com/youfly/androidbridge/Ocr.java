package com.youfly.androidbridge;

import android.graphics.Bitmap;
import android.graphics.Rect;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** On-device OCR primitives (ML Kit Chinese, bundled model). */
public class Ocr {
    public static class Hit {
        public String text;
        public int x, y;
    }

    private static TextRecognizer recognizer;

    private static synchronized TextRecognizer recognizer() {
        if (recognizer == null) {
            recognizer = TextRecognition.getClient(
                    new ChineseTextRecognizerOptions.Builder().build());
        }
        return recognizer;
    }

    public interface Callback {
        void onResult(List<Hit> hits);
    }

    public static void recognize(Bitmap bmp, Callback cb) {
        InputImage image = InputImage.fromBitmap(bmp, 0);
        recognizer().process(image)
                .addOnSuccessListener(result -> {
                    List<Hit> hits = new ArrayList<>();
                    for (Text.TextBlock block : result.getTextBlocks()) {
                        for (Text.Line line : block.getLines()) {
                            Rect r = line.getBoundingBox();
                            if (r == null) continue;
                            Hit h = new Hit();
                            h.text = line.getText();
                            h.x = r.centerX();
                            h.y = r.centerY();
                            hits.add(h);
                        }
                    }
                    cb.onResult(hits);
                })
                .addOnFailureListener(e -> cb.onResult(new ArrayList<>()));
    }

    public static String norm(String s) {
        return s == null ? "" : s.replaceAll("\\s+", "").toLowerCase();
    }

    public static Hit find(List<Hit> hits, String word) {
        String w = norm(word);
        for (Hit h : hits) {
            if (norm(h.text).equals(w)) return h;
        }
        for (Hit h : hits) {
            if (norm(h.text).contains(w)) return h;
        }
        return null;
    }

    public static JSONObject resultJson(String id, boolean ok, String msg)
            throws Exception {
        JSONObject body = new JSONObject();
        body.put("type", "cmd_result");
        body.put("id", id);
        body.put("ok", ok);
        body.put("msg", msg);
        return body;
    }

    public static JSONArray hitsJson(List<Hit> hits) throws Exception {
        JSONArray arr = new JSONArray();
        for (Hit h : hits) {
            JSONObject o = new JSONObject();
            o.put("text", h.text);
            o.put("x", h.x);
            o.put("y", h.y);
            arr.put(o);
        }
        return arr;
    }
}
