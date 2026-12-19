# R8 minification is enabled for release builds (see build.gradle.kts).
# Keep serialized models, ViewModel, WorkManager worker, and Glance/Android components intact.
-keep class com.hvboq.savingswidget.model.Savings { *; }
-keep class com.hvboq.savingswidget.model.Savings$* { *; }
-keep class com.hvboq.savingswidget.model.SavingsType { *; }
-keep class com.hvboq.savingswidget.model.SavingsType$* { *; }
-keep class com.hvboq.savingswidget.model.FreeDepositMode { *; }
-keep class com.hvboq.savingswidget.model.FreeDepositMode$* { *; }
-keep class com.hvboq.savingswidget.model.TaxType { *; }
-keep class com.hvboq.savingswidget.model.TaxType$* { *; }
-keep class com.hvboq.savingswidget.model.LocalDateSerializer { *; }
-keep class com.hvboq.savingswidget.ui.SavingsViewModel { public <init>(android.app.Application); }
-keep class com.hvboq.savingswidget.widget.MidnightRefreshWorker { *; }
-keep class com.hvboq.savingswidget.widget.SavingsAppWidget { *; }
-keep class com.hvboq.savingswidget.widget.SavingsPortfolioAppWidget { *; }
-keep class com.hvboq.savingswidget.widget.SavingsWidgetReceiver { *; }
-keep class com.hvboq.savingswidget.widget.SavingsPortfolioWidgetReceiver { *; }
-keep class com.hvboq.savingswidget.widget.SavingsWidgetConfigActivity { *; }
-keep class com.hvboq.savingswidget.MainActivity { *; }

# Strip verbose/debug/info Android Log calls in release builds to avoid leaking metadata.
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
