// Frozen UCI296-LR-1.0 coefficients from logistic.json, in featureOrder.
final class Logistic {
  private static final double[] means = {
    4.381486010213623,
    0.6303819319571315,
    0.1948068762137668,
    0.3685823203625117,
    15.986549665539812,
    7.400316478457887,
    42.95826799971229
  };
  private static final double[] scales = {
    2.971112622159099,
    1.272231115488211,
    0.9304051911852216,
    1.2776084871981583,
    8.13656227167017,
    1.9405461933946502,
    19.662631047397134
  };
  private static final double[] weights = {
    0.0735680936196768,
    0.3437273091443007,
    0.02523465371660417,
    -0.005399482966854299,
    0.023491782768429562,
    0.08740027269280784,
    0.033036116522274644,
    -1.3076661289976643,
    -0.16547487784622011,
    0.17462142940630374,
    0.17010587399122223,
    0.08384267373661856,
    0.03808481260673032,
    0.198471277780686,
    0.2595780838863786,
    0.2887968120871921,
    0.25852624410146335,
    -0.010834537200833145,
    0.009720737953700943,
    -0.04264536942746595,
    -0.04488392667413992,
    0.08653494013794105,
    -0.00011944328229420658,
    0.06852212296126034,
    -0.06300422172912137,
    -0.05995327614441715,
    0.05332157567042188,
    0.12179282461307386,
    -0.09959198429771238,
    -0.06919841942859083,
    0.04588377986242072,
    -0.05082442567236464,
    0.049710626429968756,
    -0.0764481376657413,
    0.0753343384275545
  };
  static final String[][] choices = {
    {
      "[0-10)",
      "[10-20)",
      "[20-30)",
      "[30-40)",
      "[40-50)",
      "[50-60)",
      "[60-70)",
      "[70-80)",
      "[80-90)",
      "[90-100)"
    },
    {"Female", "Male"},
    {">7", ">8", "None", "Norm"},
    {">200", ">300", "None", "Norm"},
    {"Down", "No", "Steady", "Up"},
    {"Ch", "No"},
    {"No", "Yes"}
  };

  static double score(String data) {
    String[] x = data.split(",");
    if (x.length != 14) throw new IllegalArgumentException("Missing features");
    double z = -2.3134873817848716;
    for (int i = 0; i < 7; i++) z += weights[i] * (Integer.parseInt(x[i]) - means[i]) / scales[i];
    int offset = 7;
    for (int i = 0; i < 7; i++) {
      int k = java.util.Arrays.asList(choices[i]).indexOf(x[i + 7]);
      if (k < 0) throw new IllegalArgumentException("Invalid category");
      z += weights[offset + k];
      offset += choices[i].length;
    }
    return 1 / (1 + Math.exp(-z));
  }

  static String band(double p) {
    return p >= .7 ? "HIGH" : p >= .3 ? "MEDIUM" : "LOW";
  }

  public static void main(String[] args) {
    if (Math.abs(score("7,3,1,0,13,5,36,[60-70),Female,>7,Norm,Steady,No,Yes") - 0.1885744237182833)
        > 1e-12) throw new AssertionError();
    if (Math.abs(score("1,0,0,1,2,1,4,[10-20),Male,None,None,No,No,No") - 0.038232501622465366)
        > 1e-12) throw new AssertionError();
    if (Math.abs(score("13,12,5,4,39,9,90,[40-50),Female,>8,>300,Up,Ch,Yes") - 0.7924483051323876)
        > 1e-12) throw new AssertionError();
    if (Math.abs(score("3,0,2,5,7,4,32,[90-100),Male,Norm,>200,Down,Ch,Yes") - 0.099465862434298)
        > 1e-12) throw new AssertionError();
    System.out.println("All four reference probabilities passed.");
  }
}
