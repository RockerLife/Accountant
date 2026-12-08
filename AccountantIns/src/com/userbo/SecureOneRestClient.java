package com.userbo;

import java.beans.Introspector;
import java.beans.PropertyDescriptor;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import org.json.JSONArray;
import org.json.JSONObject;
import com.osi.ws.client.objects.Privileges;
import com.osi.ws.client.objects.QuestionAnswers;
import com.osi.ws.client.objects.Questions;
import com.osi.ws.client.objects.UserDetails;
import com.osi.ws.client.objects.UserRole;

/** REST transport for the SecureOne operations used by this application. */
public final class SecureOneRestClient {
    public final String ENDPOINT_ADDRESS_PROPERTY = "endpoint";
    private String endpoint;
    private String authenticatedLogin;
    private String primaryRoleName;

    public void _setProperty(String name, String value) {
        if (!ENDPOINT_ADDRESS_PROPERTY.equals(name)) throw new IllegalArgumentException(name);
        endpoint = value;
    }

    public String isUserAuthenticate(String login, String password) throws Exception {
        authenticatedLogin = null;
        primaryRoleName = null;
        JSONObject result = post(endpoint, "strAlsId", login, "strPwd", password);
        if (result == null) return "false";
        authenticatedLogin = login;
        primaryRoleName = result.optString("primaryRoleName", "");
        return "true";
    }

    public UserRole[] getUserRole(String login) {
        if (!login.equals(authenticatedLogin) || primaryRoleName == null || primaryRoleName.isEmpty()) return new UserRole[0];
        UserRole role = new UserRole();
        role.setBus_role_nme(primaryRoleName);
        role.setIsprimary("Y");
        return new UserRole[] { role };
    }

    public UserDetails getUserDetail(String login) throws Exception {
        JSONObject response = lookup("user", login);
        if (response == null) return null;
        JSONObject json = response.getJSONObject("user");
        UserDetails detail = new UserDetails();
        for (PropertyDescriptor property : Introspector.getBeanInfo(UserDetails.class, Object.class).getPropertyDescriptors()) {
            if (property.getWriteMethod() != null && json.has(property.getName()) && !json.isNull(property.getName()))
                property.getWriteMethod().invoke(detail, json.getString(property.getName()));
        }
        return detail;
    }

    public Privileges[] getPrivileges(String login) throws Exception {
        JSONObject response = lookup("privileges", login);
        if (response == null) return null;
        JSONArray rows = response.getJSONArray("data");
        Privileges[] privileges = new Privileges[rows.length()];
        for (int i = 0; i < privileges.length; i++) {
            JSONObject row = rows.getJSONObject(i);
            Privileges privilege = new Privileges();
            privilege.setRescr_url(row.optString("rescr_url", ""));
            privilege.setRescr_shrt_nme(row.optString("rescr_shrt_nme", ""));
            privileges[i] = privilege;
        }
        return privileges;
    }

    public Questions[] getAllQuestions(String ignored) throws Exception {
        JSONObject response = post(relative("lookup/questions"));
        JSONArray rows = response.getJSONArray("data");
        Questions[] questions = new Questions[rows.length()];
        for (int i = 0; i < questions.length; i++) {
            JSONObject row = rows.getJSONObject(i);
            Questions question = new Questions();
            question.setQuesId(row.getString("quesid"));
            question.setQues(row.getString("ques"));
            questions[i] = question;
        }
        return questions;
    }

    public QuestionAnswers getChanllengingQuesAns(String login) throws Exception {
        JSONObject response = lookup("challenge", login);
        if (response == null) return null;
        JSONObject json = response.getJSONObject("data");
        QuestionAnswers answers = new QuestionAnswers();
        answers.setQues1(json.optString("ques1", ""));
        answers.setQues2(json.optString("ques2", ""));
        answers.setQues3(json.optString("ques3", ""));
        answers.setAns1(json.optString("ans1", ""));
        answers.setAns2(json.optString("ans2", ""));
        answers.setAns3(json.optString("ans3", ""));
        return answers;
    }

    public String createUser(String login, String a2, String a3, String first, String a5, String last,
            String a7, String email, String phone, String a10, String a11, String a12, String a13,
            String a14, String a15, String a16, String a17, String a18, Integer type, Integer org,
            String orgName, String password, String producerCode) throws Exception {
        return data("create", "strAlsId", login, "firstName", first, "lastName", last,
                "email", email, "phone", phone, "password", password,
                "producerCode", producerCode == null ? "" : producerCode);
    }

    public Boolean updateUserProfile(String login, String a2, String a3, String first, String a5,
            String last, String a7, String email, String phone, String a10, String a11, String a12,
            Integer questionId, Integer a14, Integer a15, String answer, String a17, String a18,
            String a19, String a20, String a21, String a22, String a23, String a24, String a25,
            Boolean a26, String a27) throws Exception {
        return Boolean.valueOf(data("profile", "strAlsId", login, "firstName", first, "lastName", last,
                "email", email, "phone", phone, "questionId", questionId.toString(), "answer", answer));
    }

    public String changePassword(String login, String oldPassword, String newPassword, String repeated) throws Exception {
        return data("password/change", "strAlsId", login, "oldPassword", oldPassword,
                "newPassword", newPassword, "reenteredPassword", repeated);
    }

    public Boolean resetPassword(String login) throws Exception {
        return Boolean.valueOf(data("password/reset", "strAlsId", login));
    }

    public String updateSubProduerStatus(String producerCode, String status) throws Exception {
        return data("producer/status", "producerCode", producerCode, "status", status);
    }

    private JSONObject lookup(String resource, String login) throws Exception {
        return post(relative("lookup/" + resource), "strAlsId", login);
    }

    private String data(String resource, String... fields) throws Exception {
        JSONObject response = post(relative("write/" + resource), fields);
        if (response == null) throw new IOException("SecureOne REST returned no data");
        return response.getString("data");
    }

    private String relative(String path) throws Exception {
        if (endpoint == null || endpoint.isEmpty()) throw new IllegalStateException("SecureOne REST URL is missing");
        return new URL(new URL(endpoint), "../" + path).toString();
    }

    private static JSONObject post(String address, String... fields) throws Exception {
        String key = System.getenv("SECUREONE_REST_API_KEY");
        if (key == null || key.isEmpty()) throw new IllegalStateException("SECUREONE_REST_API_KEY is missing");
        if (fields.length % 2 != 0) throw new IllegalArgumentException("Form fields must be name/value pairs");
        URL requestUrl = new URL(address);
        if (!"https".equalsIgnoreCase(requestUrl.getProtocol()))
            throw new IllegalArgumentException("SecureOne REST endpoint must use HTTPS");
        HttpURLConnection connection = (HttpURLConnection) requestUrl.openConnection();
        connection.setRequestMethod("POST");
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(10000);
        connection.setRequestProperty("X-API-Key", key);
        connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
        connection.setDoOutput(true);
        StringBuilder form = new StringBuilder();
        for (int i = 0; i < fields.length; i += 2) {
            if (i > 0) form.append('&');
            form.append(URLEncoder.encode(fields[i], "UTF-8")).append('=')
                    .append(URLEncoder.encode(fields[i + 1], "UTF-8"));
        }
        try {
            try (OutputStream output = connection.getOutputStream()) {
                output.write(form.toString().getBytes(StandardCharsets.UTF_8));
            }
            int status = connection.getResponseCode();
            if (status == 404) return null;
            if (status == 401 && address.endsWith("/auth/user")) return null;
            if (status != 200) throw new IOException("SecureOne REST returned HTTP " + status);
            try (InputStream input = connection.getInputStream();
                 BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
                StringBuilder body = new StringBuilder();
                char[] buffer = new char[4096];
                int count;
                while ((count = reader.read(buffer)) != -1) {
                    if (body.length() + count > 1048576) throw new IOException("SecureOne REST response is too large");
                    body.append(buffer, 0, count);
                }
                JSONObject response = new JSONObject(body.toString());
                if (!"true".equals(response.getString("result"))) throw new IOException("Invalid SecureOne REST response");
                return response;
            }
        } finally { connection.disconnect(); }
    }
}
