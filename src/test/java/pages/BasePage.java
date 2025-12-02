package pages;

import com.aventstack.chaintest.plugins.ChainTestListener;
import io.appium.java_client.AppiumDriver;
import io.appium.java_client.ios.IOSDriver;
import io.appium.java_client.pagefactory.AppiumFieldDecorator;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.TakesScreenshot;
import org.openqa.selenium.support.PageFactory;
import tests.BaseTest;

import java.io.File;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

// Removed TouchAction imports and added JS executor / map imports
import org.openqa.selenium.JavascriptExecutor;
import java.util.Map;
import java.util.HashMap;
import org.openqa.selenium.WebElement;

public class BasePage {
    protected AppiumDriver driver;
    protected tests.BaseTest testInstance;

    public BasePage(AppiumDriver driver, BaseTest testInstance) {
        this.driver = driver;
        PageFactory.initElements(new AppiumFieldDecorator(driver), this);
        // store test instance for screenshot bookkeeping / other uses
        this.testInstance = testInstance;
    }

    protected void takeScreenshot(String actionName) {
        try {
            if (driver != null) {
                File screenshot = driver.getScreenshotAs(OutputType.FILE);
                String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
                String screenshotRelPath = "screenshots/" + actionName + "_" + timestamp + ".png";
                String screenshotPath = System.getProperty("user.dir") + "/target/chaintest/" + screenshotRelPath;
                File destination = new File(screenshotPath);
                destination.getParentFile().mkdirs();
                screenshot.renameTo(destination);
                ChainTestListener.log("Action Screenshot: <a href='" + screenshotRelPath + "' target='_blank'>View Screenshot</a>");
                // Append screenshot path to BaseTest.screenshotPaths
                if (testInstance != null) {
                    tests.BaseTest.appendScreenshotPath(testInstance, screenshotRelPath);
                }
            }
        } catch (Exception e) {
            ChainTestListener.log("Failed to capture action screenshot: " + e.getMessage());
        }
    }

    // Long-press helper: press the center of the given element for durationMillis milliseconds
    public void longPress(WebElement element, long durationMillis) {
        try {
            int centerX = element.getLocation().getX() + element.getSize().getWidth() / 2;
            int centerY = element.getLocation().getY() + element.getSize().getHeight() / 2;
            JavascriptExecutor js = driver;
            Map<String, Object> params = new HashMap<>();
            params.put("x", centerX);
            params.put("y", centerY);
            params.put("duration", durationMillis);
            js.executeScript("mobile: touchAndHold", params);
            ChainTestListener.log("Performed longPress on element for " + durationMillis + " ms");
        } catch (Exception e) {
            ChainTestListener.log("longPress failed: " + e.getMessage());
        }
    }

    // Long-press helper: press at the provided coordinates for durationMillis milliseconds
    public void longPress(int x, int y, long durationMillis) {
        try {
            JavascriptExecutor js = driver;
            Map<String, Object> params = new HashMap<>();
            params.put("x", x);
            params.put("y", y);
            params.put("duration", durationMillis);
            js.executeScript("mobile: touchAndHold", params);
            ChainTestListener.log("Performed longPress at (" + x + "," + y + ") for " + durationMillis + " ms");
        } catch (Exception e) {
            ChainTestListener.log("longPress at coordinates failed: " + e.getMessage());
        }
    }
}
