mvn clean package -DskipTests
java -agentlib:native-image-agent=config-output-dir=src/main/resources/META-INF/native-image -jar target/SoundSwitcher.jar
mvn clean package -Pnative