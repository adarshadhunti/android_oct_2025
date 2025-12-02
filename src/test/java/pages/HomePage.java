package pages;

import com.aventstack.chaintest.plugins.ChainTestListener;
import io.appium.java_client.AppiumDriver;
import io.appium.java_client.pagefactory.AndroidFindBy;
import io.appium.java_client.pagefactory.AppiumFieldDecorator;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.PageFactory;
import org.testng.Assert;

import java.util.List;

public class HomePage extends BasePage {
    public HomePage(AppiumDriver driver, tests.BaseTest testInstance) {
        super(driver, testInstance);
        PageFactory.initElements(new AppiumFieldDecorator(driver), this);
    }


    @AndroidFindBy(accessibility = "Graphics")
    public WebElement foodTruckBtn;


    @AndroidFindBy(xpath = "//android.widget.TextView[@resource-id = 'android:id/text1']")
    public List<WebElement> homebuttonMenu;

    public void listHomebuttonMenu() {
        ChainTestListener.log("Listing Home Button Menu Items");

        for (WebElement menu : homebuttonMenu) {
            String menuText = menu.getText();
            System.out.println(menuText);
            ChainTestListener.log("Found menu item: " + menuText);
        }
    }
}
