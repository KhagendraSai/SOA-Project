package com.school.result.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 10-point grading scale (AICTE / UGC style) used by EduPulse Academy.
 * <pre>
 *  O  = 10 (Outstanding)   A+ = 9 (Excellent)   A = 8 (Very Good)   B+ = 7 (Good)
 *  B  = 6  (Above Average) C  = 5 (Average)     P = 4 (Pass)        F  = 0 (Fail)
 * </pre>
 * Every subject carries equal weight, so SGPA / CGPA are plain averages of the grade points.
 */
public final class GradeScale {

    private static final Map<String, Integer> POINTS;

    static {
        Map<String, Integer> points = new LinkedHashMap<>();
        points.put("O", 10);
        points.put("A+", 9);
        points.put("A", 8);
        points.put("B+", 7);
        points.put("B", 6);
        points.put("C", 5);
        points.put("P", 4);
        points.put("F", 0);
        POINTS = Collections.unmodifiableMap(points);
    }

    private GradeScale() {
    }

    public static Set<String> allowedGrades() {
        return POINTS.keySet();
    }

    public static String normalize(String grade) {
        return grade == null ? null : grade.trim().toUpperCase(Locale.ROOT);
    }

    public static boolean isValid(String grade) {
        return grade != null && POINTS.containsKey(normalize(grade));
    }

    public static int points(String grade) {
        Integer value = POINTS.get(normalize(grade));
        if (value == null) {
            throw new IllegalArgumentException("Unknown grade: " + grade);
        }
        return value;
    }

    public static boolean isPass(String grade) {
        return points(grade) > 0;
    }

    public static double round2(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    /** Classification of a CGPA on the 10-point scale. */
    public static String classify(double cgpa, boolean hasBacklogs) {
        if (hasBacklogs) {
            return "PROMOTED WITH BACKLOGS";
        }
        if (cgpa >= 8.5) {
            return "FIRST CLASS WITH DISTINCTION";
        }
        if (cgpa >= 6.5) {
            return "FIRST CLASS";
        }
        if (cgpa >= 5.5) {
            return "SECOND CLASS";
        }
        return "PASS CLASS";
    }
}
