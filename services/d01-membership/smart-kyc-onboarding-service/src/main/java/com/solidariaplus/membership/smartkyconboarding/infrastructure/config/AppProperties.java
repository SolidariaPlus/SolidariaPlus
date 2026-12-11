package com.solidariaplus.membership.smartkyconboarding.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private final Encryption encryption = new Encryption();
    private final Storage storage = new Storage();
    private final Kms kms = new Kms();
    private final Ai ai = new Ai();
    private final Mode mode = new Mode();

    public Encryption getEncryption() {
        return encryption;
    }

    public Storage getStorage() {
        return storage;
    }

    public Kms getKms() {
        return kms;
    }

    public Ai getAi() {
        return ai;
    }

    public Mode getMode() {
        return mode;
    }

    public static class Encryption {
        private String key;
        private String blindIndexKey;

        public String getKey() {
            return key;
        }

        public void setKey(String key) {
            this.key = key;
        }

        public String getBlindIndexKey() {
            return blindIndexKey;
        }

        public void setBlindIndexKey(String blindIndexKey) {
            this.blindIndexKey = blindIndexKey;
        }
    }

    public static class Storage {
        private String bucket = "kyc-documents";
        private String region = "us-west-2";

        public String getBucket() {
            return bucket;
        }

        public void setBucket(String bucket) {
            this.bucket = bucket;
        }

        public String getRegion() {
            return region;
        }

        public void setRegion(String region) {
            this.region = region;
        }
    }

    public static class Kms {
        private String keyId;

        public String getKeyId() {
            return keyId;
        }

        public void setKeyId(String keyId) {
            this.keyId = keyId;
        }
    }

    public static class Ai {
        private String bedrockModelId = "amazon.nova-lite-v1:0";
        private String region = "us-west-2";

        public String getBedrockModelId() {
            return bedrockModelId;
        }

        public void setBedrockModelId(String bedrockModelId) {
            this.bedrockModelId = bedrockModelId;
        }

        public String getRegion() {
            return region;
        }

        public void setRegion(String region) {
            this.region = region;
        }
    }

    public static class Mode {
        private String runtime = "api"; // api | worker

        public String getRuntime() {
            return runtime;
        }

        public void setRuntime(String runtime) {
            this.runtime = runtime;
        }
    }
}
