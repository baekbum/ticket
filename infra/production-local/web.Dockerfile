FROM node:24-alpine AS client-build
WORKDIR /src
COPY client-service/package*.json ./
RUN npm ci
COPY client-service/ ./
RUN npm run build

FROM node:24-alpine AS admin-build
WORKDIR /src
COPY admin-client-service/package*.json ./
RUN npm ci
COPY admin-client-service/ ./
ARG VITE_TICKSY_URL
RUN npm run build

FROM nginx:1.28-alpine AS nginx
RUN apk add --no-cache curl && rm /etc/nginx/conf.d/default.conf

FROM nginx AS ingress
COPY infra/production-local/nginx/ingress.conf.template /etc/nginx/templates/default.conf.template
COPY --from=client-build /src/dist/ /usr/share/nginx/html/
EXPOSE 443

FROM nginx AS admin-client
COPY infra/production-local/nginx/admin-client.conf /etc/nginx/conf.d/default.conf
COPY --from=admin-build /src/dist/ /usr/share/nginx/html/admin/
EXPOSE 8080
