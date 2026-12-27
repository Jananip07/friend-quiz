#!/bin/sh
set -eu

PORT="${PORT:-8080}"

# Disable Tomcat TCP shutdown port (8005) inside Docker so cloud port scanners
# only see the HTTP connector port (SIGTERM is used to stop the container).
sed -i 's/<Server port="8005"/<Server port="-1"/' /usr/local/tomcat/conf/server.xml

# Bind HTTP connector to the cloud platform's injected $PORT
sed -i "s/Connector port=\"8080\"/Connector port=\"${PORT}\"/" /usr/local/tomcat/conf/server.xml

# Ensure UTF-8 URIEncoding
if ! grep -q "URIEncoding=" /usr/local/tomcat/conf/server.xml; then
    sed -i "s/Connector port=\"${PORT}\"/Connector port=\"${PORT}\" URIEncoding=\"UTF-8\"/" /usr/local/tomcat/conf/server.xml
fi

# Read forwarded HTTPS metadata from Render / Railway proxies
if ! grep -q "RemoteIpValve" /usr/local/tomcat/conf/server.xml; then
    sed -i 's|<Host name="localhost"|<Valve className="org.apache.catalina.valves.RemoteIpValve" protocolHeader="x-forwarded-proto" remoteIpHeader="x-forwarded-for" />\n      <Host name="localhost"|' /usr/local/tomcat/conf/server.xml
fi

echo "Starting Apache Tomcat 10.1 on port ${PORT}..."
exec catalina.sh run
