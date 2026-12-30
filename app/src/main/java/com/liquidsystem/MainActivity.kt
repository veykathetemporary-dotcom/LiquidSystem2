"""

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Ask Android for the display's 120 Hz mode when it is available.
        window.attributes = window.attributes.apply {
            preferredRefreshRate = 120f
        }
        setContent { BasicLiquidDashboard() }
    }
}

@Composable
private fun LiquidPlayground() {
    var masterEnabled by remember { mutableStateOf(true) }