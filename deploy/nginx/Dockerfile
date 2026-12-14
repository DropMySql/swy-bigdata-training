FROM nginx:1.25-alpine

COPY nginx.conf /etc/nginx/nginx.conf
COPY conf.d/app.conf /etc/nginx/conf.d/app.conf
COPY html /usr/share/nginx/html

RUN mkdir -p /etc/nginx/question.d

EXPOSE 80
