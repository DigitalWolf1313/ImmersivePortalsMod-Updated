package qouteall.q_misc_util;


public class MiscUtilModEntryClient {
    public static void initClient() {
        ImplRemoteProcedureCall.initClient();
        
        MiscNetworking.initClient();
    }
}
