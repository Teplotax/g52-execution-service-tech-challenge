variable "environment" {
  type = string
}

variable "aws_region" {
  type    = string
  default = "us-east-1"
}

variable "cluster_name" {
  type = string
}

variable "service" {
  type    = string
  default = "execution-service"
}

variable "namespace" {
  type    = string
  default = "execution"
}
