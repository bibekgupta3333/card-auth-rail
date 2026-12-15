terraform {
  required_version = ">= 1.8.0, < 2.0.0"

  required_providers {
    kubernetes = {
      source  = "hashicorp/kubernetes"
      version = "~> 2.38.0"
    }
  }
}

variable "kubeconfig" {
  description = "Kubeconfig for an existing local Kubernetes cluster."
  type        = string
  default     = "~/.kube/config"
}

variable "context" {
  description = "Explicit kubeconfig context, for example kind-cardguard."
  type        = string
}

provider "kubernetes" {
  config_path    = pathexpand(var.kubeconfig)
  config_context = var.context
}

resource "kubernetes_namespace_v1" "demo" {
  metadata {
    name = local.namespace
  }
}

locals {
  namespace = "cardguard-demo"
  manifests = {
    deployment = yamldecode(file("${path.module}/../kubernetes/deployment.yaml"))
    service    = yamldecode(file("${path.module}/../kubernetes/service.yaml"))
  }
}

resource "kubernetes_manifest" "demo" {
  for_each   = local.manifests
  depends_on = [kubernetes_namespace_v1.demo]

  manifest = merge(each.value, {
    metadata = merge(each.value.metadata, {
      namespace = local.namespace
    })
  })
}

output "port_forward" {
  description = "Command to access the demo from localhost."
  value       = "kubectl --context ${var.context} -n ${local.namespace} port-forward svc/cardguard 8080:8080"
}
