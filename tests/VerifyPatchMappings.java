import app.example.patches.EnergyPatchKt;
import app.example.patches.InterstitialPatchKt;
import app.reseam.patch.CompatiblePackage;
import java.util.*;

// Native-free check: compare compiled patch metadata and mapping against the independent APK pins.
public class VerifyPatchMappings {
  public static void main(String[] args) throws Exception {
    var pins=VerifyDuolingo.FIXTURES;
    var versions=pins.keySet().stream().sorted().toList();
    var expected=List.of(new CompatiblePackage("com.duolingo", versions));
    VerifyDuolingo.check(EnergyPatchKt.getEnergyPatch().getCompatibleWith().equals(expected),"energy compatibility");
    VerifyDuolingo.check(InterstitialPatchKt.getInterstitialPatch().getCompatibleWith().equals(expected),"readiness compatibility");

    var field=InterstitialPatchKt.class.getDeclaredField("readinessTargets"); field.setAccessible(true);
    var targets=(Map<?,?>)field.get(null);
    VerifyDuolingo.check(targets.keySet().equals(pins.keySet()),"readiness version keys");
    for(String version:versions) {
      var actual=targets.get(version);
      var pin=pins.get(version).readiness();
      for(String property:List.of("dexIndex","owner","holder","observable","readyState","adsInterface","adsImplementation","readinessState")) {
        var getter=actual.getClass().getMethod("get"+Character.toUpperCase(property.charAt(0))+property.substring(1));
        getter.setAccessible(true);
        Object value=getter.invoke(actual);
        boolean matches=property.equals("dexIndex")
          ? pin.dex().equals("classes"+((int)value+1)+".dex")
          : Objects.equals(value,pin.getClass().getMethod(property).invoke(pin));
        VerifyDuolingo.check(matches,"readiness mapping: "+version+" "+property);
      }
    }
    System.out.println("PASS compiled patch metadata and exact readiness mapping for both versions");
  }
}
