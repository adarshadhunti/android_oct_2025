package tests;

import com.aventstack.chaintest.plugins.ChainTestListener;
import io.appium.java_client.AppiumDriver;
import io.appium.java_client.android.AndroidDriver;
import io.appium.java_client.ios.IOSDriver;
import io.appium.java_client.service.local.AppiumDriverLocalService;
import io.appium.java_client.service.local.AppiumServiceBuilder;
import io.appium.java_client.service.local.flags.GeneralServerFlag;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.openqa.selenium.By;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.remote.DesiredCapabilities;
import org.openqa.selenium.remote.RemoteWebElement;
import org.testng.ITestResult;
import org.testng.annotations.*;
import java.io.*;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.time.Duration;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

@Listeners(ChainTestListener.class)
public class BaseTest {
    private static final String EXCEL_FILE = System.getProperty("user.dir") + "/src/test/resources/TestResults.xlsx";
    private static final String[] HEADERS = {"Test Case Name", "Start Time", "End Time", "Execution Time (s)", "Result", "Video Path", "Screenshot Paths"};
    // Bundle id constant used by setup and teardown - keep for iOS flows; Android package can be used when needed
    private static final String BUNDLE_ID = "com.example.apple-samplecode.Food-TruckX8H8P28F4V";
    // Platform can be overridden with -Dplatform=Android or -Dplatform=iOS
    private final String PLATFORM = System.getProperty("platform", "Android");
    public AppiumDriverLocalService service;
    // Use a generic AppiumDriver so we can instantiate AndroidDriver or IOSDriver at runtime
    protected AppiumDriver driver;
    protected StringBuilder screenshotPaths = new StringBuilder(); // Add this field to store screenshot paths
    private String currentVideoPath; // Add this field to store the video path
    private long startTimeMillis;
    private long endTimeMillis;
    private boolean recordingStarted = false; // new field to track recording state
    // ADB fallback fields
    private Process adbScreenRecordProcess = null;
    private String adbRemoteVideoPath = null;
    private String adbDeviceId = null;

    /**
     * Sets up email credentials for the test report
     *
     * @param username Email username (Gmail address)
     * @param password App-specific password from Gmail
     */
    public static void setEmailCredentials(String username, String password) {
        System.setProperty("test.email.username", username);
        System.setProperty("test.email.password", password);
    }

    public static void appendScreenshotPath(BaseTest testInstance, String screenshotPath) {
        if (testInstance != null) {
            if (testInstance.screenshotPaths.length() > 0) {
                testInstance.screenshotPaths.append("; ");
            }
            testInstance.screenshotPaths.append(screenshotPath);
        }
    }

    @BeforeClass
    public void setup() throws MalformedURLException {
        DesiredCapabilities capabilities = new DesiredCapabilities();

        // Try common Appium server base paths when creating URL
        String[] possibleBasePaths = {"/wd/hub", "/"};

        // Wait for Appium service to be running (AppiumSetup should start it in @BeforeSuite)
        int serviceWaitSecs = 20;
        int waited = 0;
        while (service != null && !service.isRunning() && waited < serviceWaitSecs) {
            try {
                Thread.sleep(1000);
            } catch (InterruptedException ignored) {
            }
            waited++;
        }

        if (service == null || !service.isRunning()) {
            ChainTestListener.log("WARNING: Appium service is not running before driver setup. Proceeding to attempt connection anyway.");
        }

        boolean driverCreated = false;
        Exception lastException = null;

        for (String basePath : possibleBasePaths) {
            if (driverCreated) break;

            String urlStr = "http://127.0.0.1:4723" + basePath;
            URL serverUrl = new URL(urlStr);

            try {
                if (PLATFORM.equalsIgnoreCase("Android")) {
                    // Android capabilities (W3C compliant with appium: prefix)
                    capabilities.setCapability("platformName", "Android");
                    capabilities.setCapability("appium:deviceName", "SM-A546E");
                    capabilities.setCapability("appium:automationName", "UiAutomator2");
                    capabilities.setCapability("appium:app", "/Users/apple/Desktop/ApiDemos-debug.apk");

                    driver = new AndroidDriver(serverUrl, capabilities);
                    ChainTestListener.log("Initialized AndroidDriver with URL: " + urlStr);
                } else {
                    // iOS capabilities
                    capabilities.setCapability("platformName", "iOS");
                    capabilities.setCapability("appium:deviceName", "iPhone 14");
                    capabilities.setCapability("appium:automationName", "XCUITest");
                    capabilities.setCapability("appium:bundleId", BUNDLE_ID);

                    driver = new IOSDriver(serverUrl, capabilities);
                    ChainTestListener.log("Initialized IOSDriver with URL: " + urlStr);
                }

                driverCreated = true;
            } catch (Exception e) {
                lastException = e;
                ChainTestListener.log("Failed to create driver with URL " + urlStr + " - " + e.getMessage());
                // try next basePath
            }
        }

        // If still not created, try a couple of retries (network/server may be starting)
        int retries = 3;
        int retryDelayMs = 2000;
        int attempt = 0;
        while (!driverCreated && attempt < retries) {
            attempt++;
            try {
                Thread.sleep(retryDelayMs);
            } catch (InterruptedException ignored) {
            }

            for (String basePath : possibleBasePaths) {
                if (driverCreated) break;
                String urlStr = "http://127.0.0.1:4723" + basePath;
                URL serverUrl = new URL(urlStr);
                try {
                    if (PLATFORM.equalsIgnoreCase("Android")) {
                        driver = new AndroidDriver(serverUrl, capabilities);
                        ChainTestListener.log("Initialized AndroidDriver on retry " + attempt + " with URL: " + urlStr);
                    } else {
                        driver = new IOSDriver(serverUrl, capabilities);
                        ChainTestListener.log("Initialized IOSDriver on retry " + attempt + " with URL: " + urlStr);
                    }
                    driverCreated = true;
                } catch (Exception e) {
                    lastException = e;
                    ChainTestListener.log("Retry " + attempt + " failed for URL " + urlStr + ": " + e.getMessage());
                }
            }
        }

        if (!driverCreated) {
            ChainTestListener.log("Could not create Appium driver after retries. Throwing exception.");
            if (lastException != null) {
                throw new RuntimeException("Failed to create Appium driver: " + lastException.getMessage(), lastException);
            } else {
                throw new RuntimeException("Failed to create Appium driver: unknown error");
            }
        }

    }

    @BeforeSuite
    public void AppiumSetup() {
        AppiumServiceBuilder builder = new AppiumServiceBuilder().withAppiumJS(new File("/usr/local/bin/appium"))  // Path to appium
                .usingDriverExecutable(new File("/usr/local/bin/node"))  // Path to node
                .usingPort(4723).withIPAddress("127.0.0.1").withTimeout(Duration.ofSeconds(300)).withArgument(GeneralServerFlag.LOG_LEVEL, "info").withArgument(GeneralServerFlag.SESSION_OVERRIDE)
                // .withArgument(() -> "--allow-cors")
                .withArgument(() -> "--use-plugins", "images").withArgument(GeneralServerFlag.BASEPATH, "/");  // For Appium 2.x use "/"

        service = AppiumDriverLocalService.buildService(builder);
        service.start();
        System.out.println("SERVER STARTED");
    }

    @BeforeMethod
    public void startRecording() {
        startTimeMillis = System.currentTimeMillis();
        screenshotPaths = new StringBuilder(); // Reset screenshot paths for new test
        recordingStarted = false;
        try {
            if (driver != null) {
                // Use mobile command to start recording (works across drivers)
                try {
                    Map<String, Object> args = new HashMap<>();
                    // optional args: timeLimit (seconds), videoQuality, bitRate
                    args.put("timeLimit", 180); // 3 minutes default limit
                    args.put("videoQuality", "medium");
                    args.put("bitRate", 4000000);
                    if (PLATFORM.equalsIgnoreCase("Android")) {
                        boolean forceAdb = Boolean.parseBoolean(System.getProperty("forceAdbFallback", "false"));
                        if (forceAdb) {
                            ChainTestListener.log("forceAdbFallback=true: starting ADB screenrecord fallback immediately");
                            adbDeviceId = getAdbDeviceId();
                            String fname = "chaintest_" + System.currentTimeMillis() + ".mp4";
                            adbRemoteVideoPath = "/sdcard/" + fname;
                            adbScreenRecordProcess = startAdbScreenRecord(adbDeviceId, adbRemoteVideoPath);
                            if (adbScreenRecordProcess != null && adbScreenRecordProcess.isAlive()) {
                                recordingStarted = true;
                                ChainTestListener.log("Started ADB screenrecord fallback -> " + adbRemoteVideoPath);
                            } else {
                                ChainTestListener.log("ADB screenrecord fallback failed to start (forced)");
                            }
                        } else {
                            // Android media projection recording
                            Object startRes = driver.executeScript("mobile: startMediaProjectionRecording", args);
                            ChainTestListener.log("Called mobile: startMediaProjectionRecording, response=" + startRes);

                            // small delay to allow media projection to initialize
                            try {
                                Thread.sleep(1000);
                            } catch (InterruptedException ignored) {
                            }

                            // Tentatively consider startRes as success if non-null (some drivers return a token/map)
                            if (startRes != null) {
                                recordingStarted = true;
                            }

                            // verify recording is running when possible
                            try {
                                Object running = driver.executeScript("mobile: isMediaProjectionRecordingRunning");
                                ChainTestListener.log("isMediaProjectionRecordingRunning -> " + running);
                                if (running instanceof Boolean && (Boolean) running) {
                                    recordingStarted = true;
                                } else if (running != null && running.toString().equalsIgnoreCase("true")) {
                                    recordingStarted = true;
                                } else {
                                    // If we tentatively marked started but the running check says false, keep tentative state
                                    ChainTestListener.log("Media projection running check returned false, but start response existed");
                                }
                            } catch (Exception e) {
                                ChainTestListener.log("isMediaProjectionRecordingRunning check failed: " + e.getMessage());
                            }

                            if (recordingStarted) {
                                ChainTestListener.log("Started Android media projection recording (confirmed/tentative)");
                            } else {
                                ChainTestListener.log("Android media projection recording may not have started (validation failed)");
                                // Try ADB fallback screenrecord
                                try {
                                    adbDeviceId = getAdbDeviceId();
                                    String fname = "chaintest_" + System.currentTimeMillis() + ".mp4";
                                    adbRemoteVideoPath = "/sdcard/" + fname;
                                    adbScreenRecordProcess = startAdbScreenRecord(adbDeviceId, adbRemoteVideoPath);
                                    if (adbScreenRecordProcess != null && adbScreenRecordProcess.isAlive()) {
                                        recordingStarted = true;
                                        ChainTestListener.log("Started ADB screenrecord fallback -> " + adbRemoteVideoPath);
                                    } else {
                                        ChainTestListener.log("ADB screenrecord fallback failed to start");
                                    }
                                } catch (Exception e) {
                                    ChainTestListener.log("ADB fallback failed: " + e.getMessage());
                                }
                            }
                        }
                    } else {
                        // iOS/classic start recording
                        Object startRes = driver.executeScript("mobile: startRecordingScreen", args);
                        ChainTestListener.log("Called mobile: startRecordingScreen, response=" + startRes);
                        recordingStarted = true; // assume iOS started if no exception
                        ChainTestListener.log("Started iOS screen recording (assumed)");
                    }
                } catch (Exception ex) {
                    ChainTestListener.log("Failed to start screen recording via mobile command: " + ex.getMessage());
                }
            }
        } catch (Exception e) {
            ChainTestListener.log("Failed to start screen recording: " + e.getMessage());
            e.printStackTrace();
        }
    }

    @AfterMethod
    public void addScreenshotAndVideo(ITestResult result) {
        endTimeMillis = System.currentTimeMillis();
        // Stop and save video recording
        try {
            if (driver != null) {
                String base64Video = null;
                try {
                    if (!recordingStarted) {
                        ChainTestListener.log("Recording never started; skipping stopMediaProjectionRecording/stopRecordingScreen");
                    } else {
                        Object res;
                        if (PLATFORM.equalsIgnoreCase("Android")) {
                            res = driver.executeScript("mobile: stopMediaProjectionRecording");
                        } else {
                            res = driver.executeScript("mobile: stopRecordingScreen");
                        }

                        ChainTestListener.log("Stop recording response: " + res);

                        // Handle different possible response shapes
                        if (res instanceof String s) {
                            // If looks like base64 (long with slashes and plus), treat as base64
                            if (s.length() > 100 && s.matches("[A-Za-z0-9+/=\\n\\r]+")) {
                                base64Video = s;
                            } else if (s.startsWith("/")) {
                                // a path on device - attempt to pull
                                try {
                                    Map<String, Object> pullArgs = new HashMap<>();
                                    pullArgs.put("path", s);
                                    Object pulled = driver.executeScript("mobile: pullFile", pullArgs);
                                    if (pulled != null) base64Video = pulled.toString();
                                } catch (Exception pe) {
                                    ChainTestListener.log("Failed to pull video file from device path: " + pe.getMessage());
                                }
                            } else {
                                // Unknown string response; attempt to treat as base64 anyway
                                base64Video = s;
                            }
                        } else if (res instanceof Map map) {
                            // common keys: "value", "base64", "content", "data"
                            Object v = map.get("value");
                            if (v == null) v = map.get("base64");
                            if (v == null) v = map.get("content");
                            if (v == null) v = map.get("data");
                            if (v != null) base64Video = v.toString();

                            // If map contains path, try pulling
                            if (base64Video == null) {
                                Object pathObj = map.get("path");
                                if (pathObj == null) pathObj = map.get("file");
                                if (pathObj != null) {
                                    try {
                                        Map<String, Object> pullArgs = new HashMap<>();
                                        pullArgs.put("path", pathObj.toString());
                                        Object pulled = driver.executeScript("mobile: pullFile", pullArgs);
                                        if (pulled != null) base64Video = pulled.toString();
                                    } catch (Exception pe) {
                                        ChainTestListener.log("Failed to pull video file from device path in response map: " + pe.getMessage());
                                    }
                                }
                            }
                        }
                    }
                } catch (Exception ex) {
                    ChainTestListener.log("Failed to stop screen recording via mobile command: " + ex.getMessage());
                }

                if (base64Video != null && !base64Video.isEmpty()) {
                    // Create videos directory if it doesn't exist
                    File videoDir = new File(System.getProperty("user.dir") + File.separator + "target/chaintest/videos");
                    if (!videoDir.exists()) {
                        if (!videoDir.mkdirs()) {
                            throw new IOException("Failed to create video directory");
                        }
                    }

                    // Generate video file path
                    String timestamp = String.valueOf(System.currentTimeMillis());
                    String videoFileName = result.getName() + "_" + timestamp + ".mp4";
                    File videoFile = new File(videoDir, videoFileName);
                    currentVideoPath = "videos/" + videoFileName; // Store the video path

                    try {
                        // Decode and save video
                        byte[] decodedVideo = Base64.getDecoder().decode(base64Video);
                        Files.write(videoFile.toPath(), decodedVideo);

                        if (videoFile.exists() && videoFile.length() > 0) {
                            ChainTestListener.log("Test Recording: <a href='" + currentVideoPath + "' target='_blank'>View Video</a>");
                        } else {
                            throw new IOException("Video file was not created properly");
                        }
                    } catch (IllegalArgumentException e) {
                        ChainTestListener.log("Failed to decode video content: " + e.getMessage());
                        throw e;
                    } catch (IOException e) {
                        ChainTestListener.log("Failed to write video file: " + e.getMessage());
                        throw e;
                    }
                } else {
                    ChainTestListener.log("No video content was recorded");
                    currentVideoPath = "No video recorded";
                }
            }
        } catch (Exception e) {
            ChainTestListener.log("Failed to save video recording: " + e.getMessage());
            currentVideoPath = "Video recording failed";
            e.printStackTrace();
        }

        // Take and save screenshot
        try {
            if (driver != null) {
                File screenshot = driver.getScreenshotAs(OutputType.FILE);
                String screenshotName = result.getName() + "_" + System.currentTimeMillis() + ".png";
                String screenshotPath = "screenshots/" + screenshotName;
                File destination = new File(System.getProperty("user.dir") + "/target/chaintest/" + screenshotPath);
                destination.getParentFile().mkdirs();
                screenshot.renameTo(destination);

                if (screenshotPaths.length() > 0) {
                    screenshotPaths.append("; ");
                }
                screenshotPaths.append(screenshotPath);

                ChainTestListener.log("Screenshot: <a href='" + screenshotPath + "' target='_blank'>View Screenshot</a>");
            }
        } catch (Exception e) {
            ChainTestListener.log("Failed to capture screenshot: " + e.getMessage());
        }

        // Write test results to Excel
        writeTestResultToExcel(result);

        // Close the app on the device after each test (attempt uninstall/remove first)
        try {
            if (driver != null) {
                String appId = null;
                if (PLATFORM.equalsIgnoreCase("iOS")) {
                    appId = BUNDLE_ID;
                } else {
                    // Try to use appPackage/app ID from capabilities if present
                    Object pkg = driver.getCapabilities().getCapability("appium:appPackage");
                    if (pkg == null) pkg = driver.getCapabilities().getCapability("appPackage");
                    if (pkg != null) appId = pkg.toString();
                }

                if (appId != null && !appId.isEmpty()) {
                    try {
                        // Primary: use Appium client removeApp (returns boolean)
                        boolean removed = false;
                        try {
                            // Try to call removeApp via reflection to avoid compile-time dependency on client version
                            try {
                                java.lang.reflect.Method m = driver.getClass().getMethod("removeApp", String.class);
                                Object r = m.invoke(driver, appId);
                                if (r instanceof Boolean) {
                                    removed = (Boolean) r;
                                } else if (r != null) {
                                    removed = Boolean.parseBoolean(r.toString());
                                }
                                ChainTestListener.log("removeApp (reflection) attempted for " + appId + " -> removed=" + removed);
                            } catch (NoSuchMethodException nsme) {
                                ChainTestListener.log("removeApp method not present on driver: " + nsme.getMessage());
                            }
                        } catch (Exception e) {
                            ChainTestListener.log("removeApp (reflection) failed: " + e.getMessage());
                        }

                        // Fallback: try mobile uninstall command if removeApp didn't succeed
                        if (!removed) {
                            try {
                                Map<String, Object> uninstallArgs = new HashMap<>();
                                // some drivers expect 'bundleId' or 'appId' key; include both forms
                                uninstallArgs.put("bundleId", appId);
                                uninstallArgs.put("appId", appId);
                                driver.executeScript("mobile: uninstallApp", uninstallArgs);
                                ChainTestListener.log("Called mobile: uninstallApp for " + appId);
                            } catch (Exception ue) {
                                ChainTestListener.log("mobile uninstall fallback failed: " + ue.getMessage());
                            }
                        }
                    } catch (Exception e) {
                        ChainTestListener.log("Error while attempting to uninstall app " + appId + " - " + e.getMessage());
                    }
                } else {
                    ChainTestListener.log("No app id/package available to uninstall");
                }

                // After attempting uninstall, still try to terminate the app or quit driver to ensure a clean state
                try {
                    Map<String, Object> args = new HashMap<>();
                    if (PLATFORM.equalsIgnoreCase("iOS")) {
                        args.put("appId", BUNDLE_ID);
                    } else {
                        Object pkg = driver.getCapabilities().getCapability("appium:appPackage");
                        if (pkg == null) pkg = driver.getCapabilities().getCapability("appPackage");
                        if (pkg != null) args.put("appId", pkg.toString());
                    }

                    if (!args.isEmpty()) {
                        try {
                            driver.executeScript("mobile: terminateApp", args);
                            ChainTestListener.log("Closed app after test via mobile terminateApp command");
                        } catch (Exception e) {
                            ChainTestListener.log("Failed to terminate app via mobile command: " + e.getMessage());
                        }
                    }
                } catch (Exception e) {
                    ChainTestListener.log("Failed to attempt terminateApp after uninstall: " + e.getMessage());
                }

                // Finally, quit the driver session to ensure clean state
                try {
                    driver.quit();
                    ChainTestListener.log("Driver quit after test");
                    driver = null;
                } catch (Exception e) {
                    ChainTestListener.log("Failed to quit driver after test: " + e.getMessage());
                }
            }
        } catch (Exception e) {
            ChainTestListener.log("Failed to uninstall/close app after test: " + e.getMessage());
        }
    }

    /**
     * Writes test execution results to Excel file
     *
     * @param result The TestNG test result object
     */
    private void writeTestResultToExcel(ITestResult result) {
        try {
            File excelFile = new File(EXCEL_FILE);
            Workbook workbook;
            Sheet sheet;

            // Create new workbook if file doesn't exist
            if (!excelFile.exists()) {
                workbook = new XSSFWorkbook();
                sheet = workbook.createSheet("Test Results");

                // Create header row
                Row headerRow = sheet.createRow(0);
                CellStyle headerStyle = workbook.createCellStyle();
                headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
                headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

                Font headerFont = workbook.createFont();
                headerFont.setBold(true);
                headerStyle.setFont(headerFont);

                for (int i = 0; i < HEADERS.length; i++) {
                    Cell cell = headerRow.createCell(i);
                    cell.setCellValue(HEADERS[i]);
                    cell.setCellStyle(headerStyle);
                    sheet.autoSizeColumn(i);
                }
            } else {
                FileInputStream fis = new FileInputStream(excelFile);
                workbook = WorkbookFactory.create(fis);
                sheet = workbook.getSheet("Test Results");
                fis.close();
            }

            // Get the last row number to append new data
            int lastRowNum = sheet.getLastRowNum();
            Row newRow = sheet.createRow(lastRowNum + 1);

            // Test case name
            newRow.createCell(0).setCellValue(result.getName());

            // Start time
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
            newRow.createCell(1).setCellValue(sdf.format(new Date(startTimeMillis)));

            // End time
            newRow.createCell(2).setCellValue(sdf.format(new Date(endTimeMillis)));

            // Execution time (seconds)
            double execTimeSec = (endTimeMillis - startTimeMillis) / 1000.0;
            newRow.createCell(3).setCellValue(execTimeSec);

            // Test result
            String testResult;
            switch (result.getStatus()) {
                case ITestResult.SUCCESS:
                    testResult = "PASS";
                    break;
                case ITestResult.FAILURE:
                    testResult = "FAIL";
                    break;
                case ITestResult.SKIP:
                    testResult = "SKIP";
                    break;
                default:
                    testResult = "UNKNOWN";
            }
            newRow.createCell(4).setCellValue(testResult);

            // Video path
            newRow.createCell(5).setCellValue(currentVideoPath != null ? currentVideoPath : "No video recorded");

            // Screenshot paths
            newRow.createCell(6).setCellValue(screenshotPaths.toString());

            // Auto-size columns
            for (int i = 0; i < HEADERS.length; i++) {
                sheet.autoSizeColumn(i);
            }

            // Write the workbook to file
            try (FileOutputStream fos = new FileOutputStream(excelFile)) {
                workbook.write(fos);
                ChainTestListener.log("Test result written to Excel: " + EXCEL_FILE);
            }

            workbook.close();
        } catch (Exception e) {
            ChainTestListener.log("Failed to write test result to Excel: " + e.getMessage());
            e.printStackTrace();
        }
    }

    // Teardown: terminate app on device, quit driver and stop Appium service after entire suite
    @AfterSuite(alwaysRun = true)
    public void tearDownSuite() {
        try {
            if (driver != null) {
                try {
                    Map<String, Object> args = new HashMap<>();
                    if (PLATFORM.equalsIgnoreCase("iOS")) {
                        args.put("appId", BUNDLE_ID);
                    } else {
                        Object pkg = driver.getCapabilities().getCapability("appium:appPackage");
                        if (pkg == null) {
                            pkg = driver.getCapabilities().getCapability("appPackage");
                        }
                        if (pkg != null) {
                            args.put("appId", pkg.toString());
                        }
                    }

                    if (!args.isEmpty()) {
                        try {
                            driver.executeScript("mobile: terminateApp", args);
                            ChainTestListener.log("Terminated app on device via mobile command");
                        } catch (Exception e) {
                            ChainTestListener.log("Failed to terminate app via mobile command: " + e.getMessage());
                        }
                    } else {
                        ChainTestListener.log("No app id available to terminate; will quit driver instead");
                    }
                } catch (Exception e) {
                    ChainTestListener.log("Failed to terminate/close app: " + e.getMessage());
                }

                try {
                    driver.quit();
                    ChainTestListener.log("Driver quit successfully");
                } catch (Exception e) {
                    ChainTestListener.log("Failed to quit driver: " + e.getMessage());
                }
            }

            if (service != null && service.isRunning()) {
                try {
                    service.stop();
                    ChainTestListener.log("Appium service stopped");
                } catch (Exception e) {
                    ChainTestListener.log("Failed to stop Appium service: " + e.getMessage());
                }
            }
        } catch (Exception e) {
            ChainTestListener.log("Error during suite teardown: " + e.getMessage());
        }
    }

    // Helper: get first connected adb device id or null
    private String getAdbDeviceId() {
        try {
            Process p = new ProcessBuilder("adb", "devices").start();
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            p.getInputStream().transferTo(baos);
            p.waitFor();
            String out = baos.toString();
            for (String line : out.split("\\r?\\n")) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("List of devices")) continue;
                String[] parts = line.split("\\t");
                if (parts.length >= 2 && parts[1].equals("device")) return parts[0];
            }
        } catch (Exception e) {
            ChainTestListener.log("getAdbDeviceId failed: " + e.getMessage());
        }
        return null;
    }

    // Helper: start adb screenrecord process, returns Process or null
    private Process startAdbScreenRecord(String deviceId, String remotePath) throws IOException {
        ProcessBuilder pb;
        if (deviceId != null) {
            pb = new ProcessBuilder("adb", "-s", deviceId, "shell", "screenrecord", remotePath);
        } else {
            pb = new ProcessBuilder("adb", "shell", "screenrecord", remotePath);
        }
        pb.redirectErrorStream(true);
        // Redirect adb output to a log file for debugging
        File logDir = new File(System.getProperty("user.dir"), "target/chaintest/adblogs");
        if (!logDir.exists()) logDir.mkdirs();
        String fname = "adb_screenrecord_" + System.currentTimeMillis() + ".log";
        File outLog = new File(logDir, fname);
        pb.redirectOutput(outLog);
        ChainTestListener.log("Starting adb screenrecord (device=" + deviceId + ") -> remote:" + remotePath + ", log:" + outLog.getAbsolutePath());
        return pb.start();
    }

    // Helper: pull file from device using adb
    private boolean pullAdbFile(String deviceId, String remotePath, File localFile) throws IOException, InterruptedException {
        ProcessBuilder pb;
        if (deviceId != null) {
            pb = new ProcessBuilder("adb", "-s", deviceId, "pull", remotePath, localFile.getAbsolutePath());
        } else {
            pb = new ProcessBuilder("adb", "pull", remotePath, localFile.getAbsolutePath());
        }
        Process p = pb.start();
        p.waitFor();
        return localFile.exists() && localFile.length() > 0;
    }

    // ------------------------------------------------------------------
    // Android gesture helpers (long press, swipe, scroll)
    // These use Appium's mobile: <gesture> endpoints (UiAutomator2 / UiAutomator)
    // ------------------------------------------------------------------


    /**
     * Long-press on an element for the given duration (milliseconds).
     * Uses the Appium 'mobile: longClickGesture' which works with UiAutomator2 on Android.
     */
    public void longPress(WebElement element, int durationMillis) {
        if (element == null || driver == null) return;
        try {
            String id = null;
            if (element instanceof RemoteWebElement) id = ((RemoteWebElement) element).getId();
            Map<String, Object> args = new HashMap<>();
            if (id != null) args.put("elementId", id);
            args.put("duration", durationMillis);
            driver.executeScript("mobile: longClickGesture", args);
            ChainTestListener.log("Performed longPress on element (duration ms=" + durationMillis + ")");
        } catch (Exception e) {
            ChainTestListener.log("longPress failed: " + e.getMessage());
        }
    }

    /**
     * Long-press at absolute coordinates (x,y) for the given duration (milliseconds).
     */
    public void longPress(int x, int y, int durationMillis) {
        if (driver == null) return;
        try {
            Map<String, Object> args = new HashMap<>();
            args.put("x", x);
            args.put("y", y);
            args.put("duration", durationMillis);
            driver.executeScript("mobile: longClickGesture", args);
            ChainTestListener.log("Performed longPress at (" + x + "," + y + ") duration=" + durationMillis);
        } catch (Exception e) {
            ChainTestListener.log("longPress(x,y) failed: " + e.getMessage());
        }
    }

    /**
     * Swipe using percentage coordinates relative to the screen size.
     * startXPercent/startYPercent and endXPercent/endYPercent are in range 0.0 - 1.0
     * durationMillis is optional - keep 0 for the default quick swipe.
     */
    public void swipeByPercent(double startXPercent, double startYPercent, double endXPercent, double endYPercent, int durationMillis) {
        if (driver == null) return;
        try {
            org.openqa.selenium.Dimension size = driver.manage().window().getSize();
            int startX = (int) Math.round(size.getWidth() * startXPercent);
            int startY = (int) Math.round(size.getHeight() * startYPercent);
            int endX = (int) Math.round(size.getWidth() * endXPercent);
            int endY = (int) Math.round(size.getHeight() * endYPercent);
            swipe(startX, startY, endX, endY, durationMillis);
        } catch (Exception e) {
            ChainTestListener.log("swipeByPercent failed: " + e.getMessage());
        }
    }

    /**
     * Swipe by absolute screen coordinates using Appium's mobile: swipeGesture (UiAutomator2).
     */
    public void swipe(int startX, int startY, int endX, int endY, int durationMillis) {
        if (driver == null) return;
        try {
            Map<String, Object> args = new HashMap<>();
            args.put("startX", startX);
            args.put("startY", startY);
            args.put("endX", endX);
            args.put("endY", endY);
            if (durationMillis > 0) args.put("duration", durationMillis);
            driver.executeScript("mobile: swipeGesture", args);
            ChainTestListener.log("Swipe from (" + startX + "," + startY + ") to (" + endX + "," + endY + ")");
        } catch (Exception e) {
            ChainTestListener.log("swipe failed: " + e.getMessage());
        }
    }

    /**
     * Vertical scroll helper: scroll vertically by percentage of screen height.
     * startYPercent/endYPercent are 0.0 - 1.0
     */
    public void scrollVertical(double startYPercent, double endYPercent, int durationMillis) {
        if (driver == null) return;
        try {
            org.openqa.selenium.Dimension size = driver.manage().window().getSize();
            int centerX = size.getWidth() / 2;
            int startY = (int) Math.round(size.getHeight() * startYPercent);
            int endY = (int) Math.round(size.getHeight() * endYPercent);
            swipe(centerX, startY, centerX, endY, durationMillis);
            ChainTestListener.log("scrollVertical from pct " + startYPercent + " to " + endYPercent);
        } catch (Exception e) {
            ChainTestListener.log("scrollVertical failed: " + e.getMessage());
        }
    }

    /**
     * Scroll until the provided WebElement is visible (timeout-based).
     * This version accepts a WebElement (not a locator) and will keep trying until the
     * configured timeout elapses. Timeout can be set with -Dscroll.timeout.seconds=<secs>.
     *
     * @param element the element to make visible
     * @return the element if visible, otherwise null when timed out or on error
     */
    public WebElement scrollToElement(WebElement element) {
        if (driver == null || element == null) return null;
        int timeoutSeconds = 30; // default
        try {
            String prop = System.getProperty("scroll.timeout.seconds");
            if (prop != null && !prop.isEmpty()) timeoutSeconds = Integer.parseInt(prop);
        } catch (Exception e) {
            ChainTestListener.log("Invalid scroll.timeout.seconds value, falling back to 30s: " + e.getMessage());
        }

        long endTime = System.currentTimeMillis() + (timeoutSeconds * 1000L);
        try {
            while (System.currentTimeMillis() < endTime) {
                try {
                    if (element.isDisplayed()) {
                        ChainTestListener.log("scrollToElement: element is visible");
                        return element;
                    }
                } catch (org.openqa.selenium.StaleElementReferenceException |
                         org.openqa.selenium.NoSuchElementException se) {
                    // Element reference may not be attached yet; we'll attempt to scroll and retry
                    ChainTestListener.log("scrollToElement: element not attached/visible yet: " + se.getMessage());
                } catch (Exception ex) {
                    ChainTestListener.log("scrollToElement: unexpected element check error: " + ex.getMessage());
                }

                boolean attemptedScroll = false;
                try {
                    if (PLATFORM.equalsIgnoreCase("Android")) {
                        try {
                            org.openqa.selenium.Dimension size = driver.manage().window().getSize();
                            Map<String, Object> args = new HashMap<>();
                            args.put("left", 0);
                            args.put("top", 0);
                            args.put("width", size.getWidth());
                            args.put("height", size.getHeight());
                            args.put("direction", "down");
                            args.put("percent", 0.75);
                            driver.executeScript("mobile: scrollGesture", args);
                            attemptedScroll = true;
                            ChainTestListener.log("scrollToElement: performed mobile: scrollGesture (Android)");
                        } catch (Exception e) {
                            ChainTestListener.log("scrollToElement: mobile: scrollGesture failed - " + e.getMessage());
                            attemptedScroll = false;
                        }
                    }
                } catch (Exception e) {
                    ChainTestListener.log("scrollToElement: platform scroll attempt error: " + e.getMessage());
                }

                if (!attemptedScroll) {
                    try {
                        scrollVertical(0.8, 0.2, 600);
                        ChainTestListener.log("scrollToElement: performed fallback swipe scroll");
                    } catch (Exception e) {
                        ChainTestListener.log("scrollToElement: fallback swipe failed - " + e.getMessage());
                    }
                }

                try {
                    Thread.sleep(500);
                } catch (InterruptedException ignored) {
                }
            }

            ChainTestListener.log("scrollToElement: timed out after " + timeoutSeconds + "s waiting for element");
        } catch (Exception e) {
            ChainTestListener.log("scrollToElement: error - " + e.getMessage());
        }
        return null;
    }

    /**
     * Drag-and-drop from a source element to a target element.
     * Uses Appium 'mobile: dragGesture' on Android when available, otherwise falls back to swipe.
     *
     * @param source         source element to drag from
     * @param target         target element to drop to
     * @param durationMillis duration in milliseconds for the drag gesture (0 for default)
     */
    public void dragAndDrop(WebElement source, WebElement target, int durationMillis) {
        if (driver == null || source == null || target == null) return;
        try {
            int startX = source.getLocation().getX() + source.getSize().getWidth() / 2;
            int startY = source.getLocation().getY() + source.getSize().getHeight() / 2;
            int endX = target.getLocation().getX() + target.getSize().getWidth() / 2;
            int endY = target.getLocation().getY() + target.getSize().getHeight() / 2;

            Map<String, Object> args = new HashMap<>();
            // Prefer element ids when possible for more robust native drag gestures
            try {
                if (source instanceof RemoteWebElement) {
                    String srcId = ((RemoteWebElement) source).getId();
                    if (srcId != null && !srcId.isEmpty()) args.put("elementId", srcId);
                }
            } catch (Exception ignored) {
            }
            try {
                if (target instanceof RemoteWebElement) {
                    String tgtId = ((RemoteWebElement) target).getId();
                    if (tgtId != null && !tgtId.isEmpty()) args.put("endElementId", tgtId);
                }
            } catch (Exception ignored) {
            }

            // Include coordinates as well (some drivers prefer coords)
            args.put("startX", startX);
            args.put("startY", startY);
            args.put("endX", endX);
            args.put("endY", endY);
            if (durationMillis > 0) args.put("duration", durationMillis);

            try {
                if (PLATFORM.equalsIgnoreCase("Android")) {
                    driver.executeScript("mobile: dragGesture", args);
                    ChainTestListener.log("dragAndDrop: mobile: dragGesture executed (Android)");
                } else {
                    // iOS / other fallback: use swipe which simulates a drag reasonably
                    swipe(startX, startY, endX, endY, durationMillis);
                    ChainTestListener.log("dragAndDrop: fallback swipe executed (non-Android)");
                }
            } catch (Exception ex) {
                // Fallback to swipe if dragGesture fails
                swipe(startX, startY, endX, endY, durationMillis);
                ChainTestListener.log("dragAndDrop: dragGesture failed, performed fallback swipe - " + ex.getMessage());
            }

            ChainTestListener.log("dragAndDrop: from (" + startX + "," + startY + ") to (" + endX + "," + endY + ")");
        } catch (Exception e) {
            ChainTestListener.log("dragAndDrop failed: " + e.getMessage());
        }
    }

    /**
     * Drag-and-drop using absolute screen coordinates.
     *
     * @param startX         starting X coordinate
     * @param startY         starting Y coordinate
     * @param endX           ending X coordinate
     * @param endY           ending Y coordinate
     * @param durationMillis duration in milliseconds for the drag gesture
     */
    public void dragAndDrop(int startX, int startY, int endX, int endY, int durationMillis) {
        if (driver == null) return;
        try {
            Map<String, Object> args = new HashMap<>();
            args.put("startX", startX);
            args.put("startY", startY);
            args.put("endX", endX);
            args.put("endY", endY);
            if (durationMillis > 0) args.put("duration", durationMillis);

            try {
                if (PLATFORM.equalsIgnoreCase("Android")) {
                    driver.executeScript("mobile: dragGesture", args);
                    ChainTestListener.log("dragAndDrop(coords): mobile: dragGesture executed (Android)");
                } else {
                    swipe(startX, startY, endX, endY, durationMillis);
                    ChainTestListener.log("dragAndDrop(coords): fallback swipe executed (non-Android)");
                }
            } catch (Exception ex) {
                swipe(startX, startY, endX, endY, durationMillis);
                ChainTestListener.log("dragAndDrop(coords): dragGesture failed, performed fallback swipe - " + ex.getMessage());
            }

            ChainTestListener.log("dragAndDrop(coords): from (" + startX + "," + startY + ") to (" + endX + "," + endY + ")");
        } catch (Exception e) {
            ChainTestListener.log("dragAndDrop(coords) failed: " + e.getMessage());
        }
    }

    /**
     * Drag-and-drop using locators (finds elements then delegates to WebElement dragAndDrop).
     */
    public void dragAndDrop(By sourceBy, By targetBy, int durationMillis) {
        if (driver == null || sourceBy == null || targetBy == null) return;
        try {
            WebElement source = driver.findElement(sourceBy);
            WebElement target = driver.findElement(targetBy);
            dragAndDrop(source, target, durationMillis);
        } catch (Exception e) {
            ChainTestListener.log("dragAndDrop(By,By) failed: " + e.getMessage());
        }
    }

    /**
     * Drag an element located by sourceBy by an offset (dx,dy) in pixels.
     */
    public void dragAndDrop(By sourceBy, int offsetX, int offsetY, int durationMillis) {
        if (driver == null || sourceBy == null) return;
        try {
            WebElement source = driver.findElement(sourceBy);
            int startX = source.getLocation().getX() + source.getSize().getWidth() / 2;
            int startY = source.getLocation().getY() + source.getSize().getHeight() / 2;
            int endX = startX + offsetX;
            int endY = startY + offsetY;
            dragAndDrop(startX, startY, endX, endY, durationMillis);
        } catch (Exception e) {
            ChainTestListener.log("dragAndDrop(By,offset) failed: " + e.getMessage());
        }
    }
}
