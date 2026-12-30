package com.liquidsystem

import android.content.Context
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class LiquidSettings(
 val wallpaperBlur:Float=6f, val backgroundDim:Float=0f, val glassTransparency:Float=.065f,
 val accent:String="Ice", val animationSpeed:Float=1f, val motionIntensity:Float=.7f,
 val transitionStyle:String="Fluid", val refreshRate:Int=120, val reduceMotion:Boolean=false,
 val glassBlur:Float=28f, val refraction:Float=1f, val distortion:Float=1f,
 val reflection:Float=.7f, val highlights:Float=.75f
)
internal fun loadLiquidSettings(c:Context):LiquidSettings {
 val p=c.getSharedPreferences("liquid_settings",Context.MODE_PRIVATE)
 return LiquidSettings(p.getFloat("wallpaperBlur",6f),p.getFloat("backgroundDim",0f),p.getFloat("glassTransparency",.065f),
 p.getString("accent","Ice")?:"Ice",p.getFloat("animationSpeed",1f),p.getFloat("motionIntensity",.7f),
 p.getString("transitionStyle","Fluid")?:"Fluid",p.getInt("refreshRate",120),p.getBoolean("reduceMotion",false),
 p.getFloat("glassBlur",28f),p.getFloat("refraction",1f),p.getFloat("distortion",1f),p.getFloat("reflection",.7f),p.getFloat("highlights",.75f))
}
internal fun saveLiquidSettings(c:Context,s:LiquidSettings) {
 c.getSharedPreferences("liquid_settings",Context.MODE_PRIVATE).edit()
 .putFloat("wallpaperBlur",s.wallpaperBlur).putFloat("backgroundDim",s.backgroundDim).putFloat("glassTransparency",s.glassTransparency)
 .putString("accent",s.accent).putFloat("animationSpeed",s.animationSpeed).putFloat("motionIntensity",s.motionIntensity)
 .putString("transitionStyle",s.transitionStyle).putInt("refreshRate",s.refreshRate).putBoolean("reduceMotion",s.reduceMotion)
 .putFloat("glassBlur",s.glassBlur).putFloat("refraction",s.refraction).putFloat("distortion",s.distortion)
 .putFloat("reflection",s.reflection).putFloat("highlights",s.highlights).apply()
}
internal val AccentColors=mapOf("Ice" to Color(0xFF9ED7FF),"Mint" to Color(0xFF9BE4C4),"Violet" to Color(0xFFC1A7FF),"Rose" to Color(0xFFFFB5C8),"Amber" to Color(0xFFFFD18B))
internal val LocalLiquidGlassOpacity=compositionLocalOf{.065f}
internal val LocalLiquidGlassBlur=compositionLocalOf{28f}
internal val LocalLiquidHighlight=compositionLocalOf{.75f}
internal val LocalLiquidAccent=compositionLocalOf{Color(0xFF9ED7FF)}
internal val LocalSettingsHaze=compositionLocalOf<dev.chrisbanes.haze.HazeState>{error("Settings haze state not provided")}

@Composable
internal fun SettingsScreen(hazeState:dev.chrisbanes.haze.HazeState,settings:LiquidSettings,onSettingsChange:(LiquidSettings)->Unit,category:String?,onCategoryChange:(String?)->Unit,onBack:()->Unit) {
 val context= LocalContext.current
 val accent=AccentColors[settings.accent]?:AccentColors.getValue("Ice")
 CompositionLocalProvider(LocalSettingsHaze provides hazeState) {
 Column(Modifier.fillMaxSize().statusBarsPadding().padding(start=21.dp,end=21.dp,top=18.dp),verticalArrangement=Arrangement.spacedBy(17.dp)) {
  Row(verticalAlignment=Alignment.CenterVertically) {
   Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(.065f)).border(1.dp,Color.White.copy(.14f),RoundedCornerShape(14.dp)).clickable{if(category!=null)onCategoryChange(null) else onBack()},contentAlignment=Alignment.Center){Icon(Icons.Default.ArrowBack,null,tint=Color.White)}
   Spacer(Modifier.width(13.dp)); Column { Text("LIQUID SYSTEM",color=Color(0xFFF5F8FF),fontSize=13.sp,fontWeight=FontWeight.Bold,letterSpacing=1.8.sp); Text(if(category==null)"CONTROL CENTRE" else "SETTINGS  /  "+category!!.uppercase(),color=Color(0xFF9BC9B7),fontSize=9.sp,letterSpacing=1.4.sp) }
  }
  AnimatedContent(
   targetState=category,
   transitionSpec={
    if(settings.reduceMotion || settings.transitionStyle=="Fade") {
     fadeIn(tween(if(settings.reduceMotion)110 else 190)) togetherWith
      fadeOut(tween(if(settings.reduceMotion)90 else 160))
    } else {
     val speed=settings.animationSpeed.coerceIn(.5f,1.5f)
     val opening=targetState!=null
     if(opening) {
      (slideInHorizontally(tween((320f/speed).toInt())){it/5}+fadeIn(tween((240f/speed).toInt()))) togetherWith
       (slideOutHorizontally(tween((240f/speed).toInt())){-it/9}+fadeOut(tween((200f/speed).toInt())))
     } else {
      (slideInHorizontally(tween((300f/speed).toInt())){-it/7}+fadeIn(tween((230f/speed).toInt()))) togetherWith
       (slideOutHorizontally(tween((240f/speed).toInt())){it/6}+fadeOut(tween((190f/speed).toInt())))
     }
    }
   },
   label="Settings window navigation"
  ,
   modifier=Modifier.weight(1f).fillMaxWidth()
  ) { activeCategory ->
  Column(
   Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom=36.dp),
   verticalArrangement=Arrangement.spacedBy(17.dp)
  ) {
  if(activeCategory==null) {
   Column(verticalArrangement=Arrangement.spacedBy(6.dp)){Text("PERSONALISE",color=accent,fontSize=9.sp,letterSpacing=1.8.sp,fontWeight=FontWeight.Bold);Text("Settings",color=Color(0xFFF5F8FF),fontSize=32.sp,fontWeight=FontWeight.SemiBold,letterSpacing=(-.8).sp);Text("Make every layer feel like yours.",color=Color(0xFFA4AEC2),fontSize=13.sp)}
   GlassCard(hazeState){Box(Modifier.fillMaxWidth().height(116.dp).clip(RoundedCornerShape(19.dp)).background(Brush.linearGradient(listOf(Color(0xFF173B43),Color(0xFF263354),Color(0xFF44345A))))){Box(Modifier.align(Alignment.CenterEnd).size(145.dp).background(Brush.radialGradient(listOf(accent.copy(.38f),Color.Transparent)),CircleShape));Column(Modifier.align(Alignment.CenterStart).padding(17.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){Text("YOUR INTERFACE",color=Color.White.copy(.65f),fontSize=8.sp,letterSpacing=1.5.sp);Text("Shape the atmosphere.",color=Color.White,fontSize=19.sp,fontWeight=FontWeight.SemiBold);Text("Five studios · one fluid experience",color=Color.White.copy(.7f),fontSize=10.sp)}}}
   val cats=listOf(listOf("Appearance","Wallpaper, colour and glass surfaces","◈"),listOf("Animation & Performance","Motion, refresh rate and transitions","⌁"),listOf("Liquid Effects","Refraction, blur and reflections","✧"),listOf("System & Device","Device details and integration status","◉"),listOf("About Liquid System","Version, changes and acknowledgements","✳"))
   cats.forEach{item->GlassCard(hazeState){Row(Modifier.fillMaxWidth().clickable{onCategoryChange(item[0])},verticalAlignment=Alignment.CenterVertically){Box(Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(Brush.linearGradient(listOf(accent.copy(.24f),Color(0xFF8065E8).copy(.17f)))).border(1.dp,Color.White.copy(.13f),RoundedCornerShape(15.dp)),contentAlignment=Alignment.Center){Text(item[2],color=accent,fontSize=23.sp)};Spacer(Modifier.width(13.dp));Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){Text(item[0],color=Color(0xFFF5F8FF),fontSize=14.sp,fontWeight=FontWeight.SemiBold);Text(item[1],color=Color(0xFFA4AEC2),fontSize=10.sp)};Icon(Icons.Default.ChevronRight,null,tint=Color.White.copy(.65f))}}}
   Text("CHANGES APPLY LIVE · PREFERENCES SAVED ON THIS DEVICE",color=Color(0xFFA4AEC2).copy(.7f),fontSize=8.sp,letterSpacing=1.sp)
  } else {
   Column(verticalArrangement=Arrangement.spacedBy(6.dp)){Text("SETTINGS STUDIO",color=accent,fontSize=9.sp,letterSpacing=1.8.sp,fontWeight=FontWeight.Bold);Text(activeCategory!!,color=Color(0xFFF5F8FF),fontSize=29.sp,fontWeight=FontWeight.SemiBold);Text("Changes are saved automatically on this device.",color=Color(0xFFA4AEC2),fontSize=12.sp)}
   when(activeCategory) {
    "Appearance"->{
     SettingsGroup(hazeState,"WALLPAPER & ATMOSPHERE"){SettingSlider("Wallpaper blur",settings.wallpaperBlur.toInt().toString()+" dp",settings.wallpaperBlur,0f,20f,accent){onSettingsChange(settings.copy(wallpaperBlur=it))};SettingSlider("Background dimming",(settings.backgroundDim*100).toInt().toString()+"%",settings.backgroundDim,0f,.65f,accent){onSettingsChange(settings.copy(backgroundDim=it))};SettingSlider("Glass transparency",(settings.glassTransparency*100).toInt().toString()+"%",settings.glassTransparency,.025f,.18f,accent){onSettingsChange(settings.copy(glassTransparency=it))}}
     SettingsGroup(hazeState,"ACCENT COLOUR"){Text("Choose the colour used for highlights and settings accents.",color=Color(0xFFA4AEC2),fontSize=11.sp);Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){AccentColors.forEach{(name,color)->Column(Modifier.weight(1f).clickable{onSettingsChange(settings.copy(accent=name))},horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(7.dp)){Box(Modifier.size(37.dp).clip(CircleShape).background(color).border(if(settings.accent==name)2.dp else 1.dp,if(settings.accent==name)Color.White else Color.White.copy(.25f),CircleShape),contentAlignment=Alignment.Center){if(settings.accent==name)Icon(Icons.Default.Check,null,tint=Color(0xFF15202D))};Text(name,color=Color(0xFFA4AEC2),fontSize=9.sp)}}}}
    }
    "Animation & Performance"->{
     SettingsGroup(hazeState,"MOTION"){SettingSlider("Animation speed",(settings.animationSpeed*100).toInt().toString()+"%",settings.animationSpeed,.5f,1.5f,accent){onSettingsChange(settings.copy(animationSpeed=it))};SettingSlider("Motion intensity",(settings.motionIntensity*100).toInt().toString()+"%",settings.motionIntensity,0f,1f,accent){onSettingsChange(settings.copy(motionIntensity=it))};SettingChoice("Transition style",listOf("Fluid","Fade","Slide"),settings.transitionStyle,accent){onSettingsChange(settings.copy(transitionStyle=it))};SettingToggle("Reduce motion","Use simpler, shorter transitions.",settings.reduceMotion,accent){onSettingsChange(settings.copy(reduceMotion=it))}}
     SettingsGroup(hazeState,"DISPLAY REFRESH RATE"){SettingChoice("Preferred refresh rate",listOf("60 Hz","120 Hz"),settings.refreshRate.toString()+" Hz",accent){onSettingsChange(settings.copy(refreshRate=if(it.startsWith("60"))60 else 120))};Text("Requests this mode from Android. The system may choose a different rate based on display policy, battery and thermal state.",color=Color(0xFFA4AEC2),fontSize=10.sp,lineHeight=15.sp)}
    }
    "Liquid Effects"->SettingsGroup(hazeState,"GLASS & REFRACTION"){SettingSlider("Glass blur",settings.glassBlur.toInt().toString()+" dp",settings.glassBlur,4f,42f,accent){onSettingsChange(settings.copy(glassBlur=it))};SettingSlider("Refraction strength",(settings.refraction*100).toInt().toString()+"%",settings.refraction,0f,1.8f,accent){onSettingsChange(settings.copy(refraction=it))};SettingSlider("Liquid distortion",(settings.distortion*100).toInt().toString()+"%",settings.distortion,0f,1.8f,accent){onSettingsChange(settings.copy(distortion=it))};SettingSlider("Reflection intensity",(settings.reflection*100).toInt().toString()+"%",settings.reflection,0f,1f,accent){onSettingsChange(settings.copy(reflection=it))};SettingSlider("Glass highlights",(settings.highlights*100).toInt().toString()+"%",settings.highlights,0f,1f,accent){onSettingsChange(settings.copy(highlights=it))}}
    "System & Device"->{
     var rootResult by remember { mutableStateOf(RootVerificationResult(false,"Not checked yet")) }
     var checkingRoot by remember { mutableStateOf(false) }
     val scope= rememberCoroutineScope()
     SettingsGroup(hazeState,"DEVICE INFORMATION"){SettingInfo("Device",Build.MANUFACTURER+" "+Build.MODEL);SettingInfo("Android version","Android "+Build.VERSION.RELEASE+" · API "+Build.VERSION.SDK_INT);SettingInfo("Build",Build.DISPLAY.ifBlank{Build.ID});SettingInfo("Architecture",Build.SUPPORTED_ABIS.firstOrNull()?:"Unknown")}
     SettingsGroup(hazeState,"ROOT CONNECTION"){
      SettingStatus("Privileged access",rootResult.message,rootResult.granted)
      Spacer(Modifier.height(9.dp))
      LiquidButton(if(checkingRoot)"Waiting for root manager…" else if(rootResult.granted)"Verify root again" else "Request & verify root access",accent,enabled=!checkingRoot){
       scope.launch {
        checkingRoot=true
        rootResult=withContext(Dispatchers.IO){RootAccessBridge.verifyAccess()}
        checkingRoot=false
       }
      }
      Text("Uses the standard su interface supported by OneSU / KernelSU. Your root manager may show an authorization prompt. No system settings or files are changed by this check.",color=Color(0xFFA4AEC2),fontSize=10.sp,lineHeight=15.sp)
     }
     SettingsGroup(hazeState,"MODULE INTEGRATION"){SettingStatus("Liquid System module","Includes the Now Bar hook",false);Text("Enable Liquid System in LSPosed with System UI in its scope. The only system hook is for the Now Bar, and it changes nothing until you turn it on under System UI → Now bar, which also shows whether it loaded.",color=Color(0xFFA4AEC2),fontSize=10.sp,lineHeight=15.sp)}
     SettingsGroup(hazeState,"DEVICE COMPATIBILITY"){SettingStatus("Android compatibility","Android "+Build.VERSION.SDK_INT+" · app interface available",true);SettingInfo("Root interface","OneSU / KernelSU · su -c")}
    }
    else->{
     val version=runCatching{context.packageManager.getPackageInfo(context.packageName,0).versionName?:"Unknown"}.getOrDefault("Unknown")
     val code=runCatching{context.packageManager.getPackageInfo(context.packageName,0).longVersionCode.toString()}.getOrDefault("Unknown")
     SettingsGroup(hazeState,"LIQUID SYSTEM"){SettingInfo("Application","Liquid System");SettingInfo("App version",version);SettingInfo("Version code",code);SettingInfo("Build fingerprint",Build.FINGERPRINT.take(42))}
     SettingsGroup(hazeState,"WHAT'S INCLUDED"){SettingInfo("Current release","Experimental UI preview");SettingInfo("Visual system","Liquid glass · winter wallpaper · motion");SettingInfo("Root integration","OneSU / KernelSU permission-gated bridge");SettingInfo("Credits","AndroidX Compose and Haze");Text("A consolidated third-party licence viewer has not yet been added.",color=Color(0xFFA4AEC2),fontSize=10.sp)}
    }
   }
  }
  }
  }
 }
 }
}
@Composable internal fun SettingsGroup(h:dev.chrisbanes.haze.HazeState,title:String,content:@Composable ColumnScope.()->Unit){GlassCard(h){Text(title,color=Color(0xFFA4AEC2),fontSize=9.sp,letterSpacing=1.5.sp,fontWeight=FontWeight.SemiBold);Spacer(Modifier.height(13.dp));content()}}
@Composable internal fun SettingSlider(title:String,label:String,value:Float,min:Float,max:Float,accent:Color,onValue:(Float)->Unit){Column(Modifier.testTag("slider:"+title),verticalArrangement=Arrangement.spacedBy(5.dp)){Row(verticalAlignment=Alignment.CenterVertically){Text(title,color=Color(0xFFF5F8FF),fontSize=12.sp,fontWeight=FontWeight.Medium);Spacer(Modifier.weight(1f));Text(label,color=accent,fontSize=11.sp,fontWeight=FontWeight.SemiBold)};GlassSlider(value=((value-min)/(max-min).coerceAtLeast(.0001f)).coerceIn(0f,1f),hazeState=LocalSettingsHaze.current,onLensPosition={},onMotion={_,_->},onValueChange={onValue(min+it*(max-min))})}}
@Composable internal fun SettingChoice(title:String,choices:List<String>,selected:String,accent:Color,onSelect:(String)->Unit){Column(verticalArrangement=Arrangement.spacedBy(9.dp)){if(title.isNotEmpty())Text(title,color=Color(0xFFF5F8FF),fontSize=12.sp,fontWeight=FontWeight.Medium);Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(7.dp)){choices.forEach{choice->val active=choice==selected;Box(Modifier.clip(RoundedCornerShape(30.dp)).background(if(active)accent.copy(.2f) else Color.White.copy(.055f)).border(1.dp,if(active)accent.copy(.65f) else Color.White.copy(.12f),RoundedCornerShape(30.dp)).clickable{onSelect(choice)}.padding(horizontal=13.dp,vertical=9.dp)){Text(choice,color=if(active)accent else Color(0xFFA4AEC2),fontSize=10.sp,fontWeight=if(active)FontWeight.SemiBold else FontWeight.Normal)}}}}}
@Composable internal fun SettingToggle(title:String,subtitle:String,checked:Boolean,accent:Color,onChange:(Boolean)->Unit){Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){Text(title,color=Color(0xFFF5F8FF),fontSize=12.sp,fontWeight=FontWeight.Medium);Text(subtitle,color=Color(0xFFA4AEC2),fontSize=10.sp)};GlassSwitch(checked=checked,hazeState=LocalSettingsHaze.current,onLensPosition={},onCheckedChange=onChange)}}
@Composable internal fun SettingInfo(title:String,value:String){Row(Modifier.fillMaxWidth().padding(vertical=5.dp),verticalAlignment=Alignment.Top){Text(title,color=Color(0xFFA4AEC2),fontSize=11.sp,modifier=Modifier.weight(1f));Text(value,color=Color(0xFFF5F8FF),fontSize=11.sp,fontWeight=FontWeight.Medium,modifier=Modifier.weight(1.2f))}}
@Composable internal fun SettingStatus(title:String,value:String,available:Boolean){Row(Modifier.fillMaxWidth().padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically){Box(Modifier.size(7.dp).clip(CircleShape).background(if(available)Color(0xFF8FD6B2) else Color(0xFFD8B77F)));Spacer(Modifier.width(9.dp));Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){Text(title,color=Color(0xFFF5F8FF),fontSize=11.sp,fontWeight=FontWeight.Medium);Text(value,color=Color(0xFFA4AEC2),fontSize=10.sp)}}}
@Composable internal fun LiquidButton(text:String,accent:Color,modifier:Modifier=Modifier.fillMaxWidth(),enabled:Boolean=true,onClick:()->Unit){Box(modifier.clip(RoundedCornerShape(15.dp)).background(Brush.linearGradient(listOf(accent.copy(.25f),Color(0xFF7867D8).copy(.2f)))).border(1.dp,Color.White.copy(.16f),RoundedCornerShape(15.dp)).clickable(enabled=enabled,onClick=onClick).padding(horizontal=16.dp,vertical=13.dp),contentAlignment=Alignment.Center){Text(text,color=Color(0xFFF5F8FF),fontSize=12.sp,fontWeight=FontWeight.SemiBold)}}
