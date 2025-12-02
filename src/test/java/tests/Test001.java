package tests;
import com.aventstack.chaintest.plugins.ChainTestListener;
import org.testng.annotations.Listeners;
import org.testng.annotations.Test;
import org.openqa.selenium.By;
import pages.HomePage;

@Listeners(ChainTestListener.class)
public class Test001 extends BaseTest {
    @Test(description = "Verify Food Truck Menu Selection")
    public void testFoodTruckMenuSelection() {
        // Test initialization
        ChainTestListener.log("Starting Food Truck Menu Selection Test");
        HomePage homePage = new HomePage(driver, this);
        homePage.listHomebuttonMenu();
    }

    @Test(description = "Example: drag and drop usage")
    public void testDragAndDropExample() {
        ChainTestListener.log("Starting drag-and-drop example test");
        // NOTE: replace these placeholder locators with real ones from your app
        By source = By.id("com.example:id/source_element");
        By target = By.id("com.example:id/target_element");

        try {
            // Will find elements and perform drag-and-drop (600 ms duration)
            dragAndDrop(source, target, 600);
            ChainTestListener.log("dragAndDrop example executed");
        } catch (Exception e) {
            ChainTestListener.log("dragAndDrop example failed: " + e.getMessage());
        }
    }
}