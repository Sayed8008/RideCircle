package backend;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;

/** Academic details stored with the roster's verification marker. Supports older markers. */
final class StudentMetadata {
    private static final Base64.Encoder ENCODER=Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODER=Base64.getUrlDecoder();
    final String status, department, intake, section;

    StudentMetadata(String status,String department,String intake,String section) {
        this.status=status;this.department=department;this.intake=intake;this.section=section;
    }

    static String departmentFor(String email) {
        if(email==null || !email.contains("@"))return "";
        String domain=email.substring(email.indexOf('@')+1).toLowerCase(Locale.ROOT);
        return switch(domain) {
            case "cse.bubt.edu.bd" -> "CSE";
            case "eee.bubt.edu.bd" -> "EEE";
            case "bba.bubt.edu.bd" -> "BBA";
            default -> "";
        };
    }

    static StudentMetadata read(String marker,String email) {
        if(marker!=null && marker.startsWith("R2|"))try {
            String[] parts=marker.split("\\|",-1);
            if(parts.length==5)return new StudentMetadata(parts[1],decode(parts[2]),decode(parts[3]),decode(parts[4]));
        }catch(IllegalArgumentException ignored) { /* Keep legacy records readable. */ }
        String state="REJECTED".equals(marker)?"R":"ADMIN".equals(marker)||"DEMO".equals(marker)?"A":"P";
        return new StudentMetadata(state,departmentFor(email),"","");
    }

    StudentMetadata withStatus(String newStatus) { return new StudentMetadata(newStatus,department,intake,section); }
    StudentMetadata withDetails(String dept,String intake,String section) { return new StudentMetadata(status,dept,intake,section); }
    boolean rejected() { return "R".equals(status); }

    String encode() {
        String result="R2|"+status+"|"+encode(department)+"|"+encode(intake)+"|"+encode(section);
        if(result.length()>255)throw new IllegalArgumentException("Academic details are too long");
        return result;
    }
    private static String encode(String value) { return ENCODER.encodeToString(value.getBytes(StandardCharsets.UTF_8)); }
    private static String decode(String value) { return new String(DECODER.decode(value),StandardCharsets.UTF_8); }
}
